# 设计说明

这份文档解释代码里的关键取舍，重点写失败分支和兜底路径。业务规则以代码为准，行号会随改动漂移，引用时同时给出类名和方法名。

## 1. 请求链路与鉴权边界

前端只访问 `gateway-service:8080`。网关的 `GlobalAuthFilter` 先做四件事：拒绝 `/inner/**`、生成或透传 traceId、匹配白名单、校验 JWT。校验通过后把 `X-User-Id`、`X-User-Name`、`X-Role` 透传给下游，但下游仍会用 JWT 再解析一次，不把网关头当成可信身份。

| 位置 | 行为 | 代码 |
|---|---|---|
| 网关过滤器 | `/inner/**` 直接 403；白名单放行；JWT 失败 401 | `gateway-service/.../GlobalAuthFilter.java:46` |
| 网关白名单 | 登录、注册、场馆浏览、拼场大厅、券模板 | `gateway-service/src/main/resources/application.yml` |
| 服务内校验 | `AuthVerifyFilter` 再解析 token，填充 `UserContext` | `fitvenue-common/.../AuthVerifyFilter.java` |
| 内部接口 | `/inner/**` 只允许服务间 Feign 调用，网关层已隔离 | `fitvenue-api/.../feign/*.java` |

JWT 密钥与内部令牌来自 `fitvenue.auth.secret`、`fitvenue.auth.inner-token`。本地默认值在 `AuthProperties`，Nacos 的 `fitvenue-shared.yaml` 会覆盖它。`optional:nacos` 让 Nacos 不可用时服务仍能启动，代价是配置没推上去时看起来一切正常，直到跨服务调用出现 401。这个风险在 `docs/deploy.md` 的排错章节单独写了。

## 2. 跨服务下单：Seata AT + Redis 孤儿锁

下单要写订单库，同时锁场馆库的时段。两个库不在一个本地事务里，只靠本地事务会出现“订单建了、时段没锁住”或“时段锁了、订单回滚后没人释放”。

`OrderService.createOrder`（`order-service/.../OrderService.java:93`）的步骤：

1. `requestId` 做 Redis `SETNX`，10 分钟窗口，挡重复提交（`:100`）。
2. Redisson 用户锁，等待 3 秒、租期 65 秒，串行化同一用户的下单（`:110`）。
3. Feign 拉时段快照，校验场馆、日期、状态、价格（`:130` 起）。
4. 拼场单校验信用分并计算 AA 份额；优惠券 CAS 锁定。
5. `transactionTemplate` 内写订单、明细、拼场团，注册 `afterCommit` 发送延迟关单消息（`:228`）。
6. Feign 调 `VenueService.lockSlots`，Lua 预扣 Redis 状态位，再走 DB CAS（`venue-service/.../SlotService.java:81`）。
7. 任一步抛异常，`@GlobalTransactional` 回滚订单库与场馆库的 AT 分支。

Redis 锁位不受 Seata 管理。Lua 预扣成功、后续 DB CAS 失败时，`lockSlots` 会把本次置过的 key 回置为 `"1"`；如果 Feign 响应丢失或全局事务在更晚阶段回滚，Redis 可能停留在 `"2"`。这类孤儿锁由两层兜底：

| 兜底 | 触发 | 作用 |
|---|---|---|
| 锁定位 TTL | 35 分钟 | `LOCK_TTL_SECONDS = 35 * 60`，到期自动释放 |
| `SlotReconcileJob` | 每 30 分钟 | 清理“DB 可约但 Redis 为锁定”的孤儿位；复位 DB 中无归属订单的锁定行 |

`SlotReconcileJob`（`venue-service/.../job/SlotReconcileJob.java:40`）只扫当天时段，未来日期的孤儿位靠 TTL。这样缩小了扫描范围，代价是未来日期的脏锁最多存在 35 分钟。

失败分支：

| 失败点 | 返回/表现 | 处理 | 残留风险 |
|---|---|---|---|
| 幂等键已存在 | `ORDER_DUPLICATE` | 直接拒绝 | 无 |
| 用户锁 3 秒未拿到 | `ORDER_DUPLICATE` | 直接拒绝 | 无 |
| 时段不存在/已锁/已过期 | `SLOT_*` 业务异常 | 未写订单 | 无 |
| 优惠券锁定失败 | `COUPON_*` | 未写订单 | 券状态未变 |
| 本地订单写入失败 | 事务回滚 | Seata 回滚远程分支 | Redis 预扣可能残留，靠 TTL/对账 |
| `lockSlots` DB CAS 失败 | `SLOT_CONFLICT` | 回置 Redis key，抛异常触发全局回滚 | 回置本身失败时靠 TTL |
| Seata TC 不可用 | 下单直接失败 | 无本地写入 | 下单链路不可用 |
| 延迟消息发送失败 | 下单仍成功 | `OrderTimeoutJob` 每 5 分钟兜底 | 时段最多多占 5 分钟 |

代价是 Seata TC 成为下单链路的单点，AT 全局锁也会放大冲突。Redis 与 DB 之间是最终一致，不是实时一致；对账任务只能收敛，不能保证每一刻都正确。

## 3. 幂等与状态机

### 订单状态

`Order` 的状态常量在 `order-service/.../entity/Order.java:32`：

| 状态 | 值 | 允许的下一步 |
|---|---|---|
| 待支付 | 1 | 支付 1→2；取消/超时 1→4 |
| 已支付 | 2 | 核销或自动完成 2→3；拼场失败退款 2→5 |
| 已完成 | 3 | 终态 |
| 已取消 | 4 | 终态 |
| 已退款 | 5 | 终态 |

支付、取消、关单都先拿 `order:lock:no:{orderNo}`，再用 `WHERE status = 当前状态` 的 CAS 更新。影响行数为 0 就抛业务异常或直接返回，不会覆盖别人的状态。

`payInTx`（`OrderService.java:282`）先插 `t_payment_record`，再 CAS 1→2。流水是凭证，状态更新失败会连同流水一起回滚，不会出现“扣了钱、订单没变”的本地记录。支付前还会校验 `payTimeoutAt`，防止前端倒计时被绕过。

### 拼场状态

`BookingGroup` 的状态常量在 `order-service/.../entity/BookingGroup.java:25`：

| 状态 | 值 | 迁移 |
|---|---|---|
| 招募中 | 0 | 满员 0→1；到期 0→2；发起人超时 0→3 |
| 已成团 | 1 | 终态 |
| 已失败 | 2 | 终态，触发退款 |
| 已取消 | 3 | 终态 |

成员支付推进成团进度时，`GroupService.onMemberPaid`（`GroupService.java:220`）用 `joined_num < need_num` 的 CAS 加 1，再用 `0→1` 的 CAS 抢占成团权。两个并发成员同时支付，只有一个能把团改成已成团，另一个的 `joined_num` 更新会失败并回滚。

失败分支：

| 场景 | 处理 | 代码 |
|---|---|---|
| 同一用户重复加入 | `uk_group_user` 唯一键，抛 `GROUP_STATUS_ERROR` | `GroupService.java:241` |
| 团已满 | `joined_num` CAS 0 行，抛 `GROUP_FULL` | `GroupService.java:250` |
| 团已结束仍支付 | `payInTx` 校验团状态，抛 `GROUP_STATUS_ERROR` | `OrderService.java:298` |
| 发起人未支付，成员先付 | `onMemberPaid` 校验关联订单已支付 | `GroupService.java:227` |
| 成团确认时段失败 | 本地事务回滚，订单回到未支付；延迟关单会释放时段 | `GroupService.java:264` |
| 退款重复触发 | `2→5` CAS，0 行直接返回 | `GroupService.java:339` |

## 4. 延迟关单：消息与定时任务双保险

订单创建成功后，`afterCommit` 投递 `T_ORDER_DELAY_CLOSE`，延时取 `fitvenue.order.pay-timeout-minutes`（默认 15 分钟）。`OrderDelayCloseListener` 收到消息后调用 `OrderService.closeIfUnpaid`（`OrderService.java:409`）。

关单流程在订单锁内执行：先查订单，订单不存在直接返回（Seata 回滚后的幽灵消息）；状态不是待支付直接返回（重复消息）；否则释放时段、CAS 1→4、退券，拼场发起人单还会联动取消团。

| 失败点 | 处理 | 兜底 |
|---|---|---|
| 消息发送失败 | 只记日志，下单不回滚 | `OrderTimeoutJob` 每 5 分钟扫 `pay_timeout_at` |
| 消息重复 | 状态判断直接返回 | 无 |
| 幽灵消息（订单不存在） | 记 warn 后确认消费 | 无 |
| 释放时段失败 | 记日志，继续关单 | `SlotReconcileJob` 复位僵尸锁定 |
| MQ 与 Job 同时处理 | 订单锁 + CAS，只有一方成功 | 无 |

这里没有做 transactional outbox：消息在本地事务提交后发送，发送失败只靠 Job。好处是没有多一张 outbox 表和投递器，代价是关单可能晚 5 分钟，且消息发送失败与订单提交之间没有原子保证。

## 5. 拼场退款链路

`GroupService.createGroupForOrder`（`GroupService.java:78`）创建团时写入 `joined_num=0` 和 `expireAt`，并在 `afterCommit` 投递 `T_GROUP_DELAY_CLOSE`。`expireAt` 取“开场前 2 小时”和“创建后 24 小时”的较早值，最少保底 10 分钟。

到期未满员时，`GroupDelayCloseListener` 和 `groupExpireJob` 都会调用 `failGroup`（`GroupService.java:274`）：

1. CAS `0→2` 抢占处理权，抢不到直接返回。
2. 释放团主订单锁定的整包时段。
3. 发起人订单 `2→5`，写退款流水。
4. 已支付成员逐个 `2→5`，成员状态改为已退款。
5. 未支付成员订单 `1→4`，退券。

退款是模拟的：`PaymentRecord.channel` 固定 `MOCK`，`refundOrder` 只改状态和写流水，没有调用外部支付渠道。真实退款需要渠道回调、签名校验和退款单查询，这部分没有做。

失败分支：

| 失败点 | 处理 | 残留 |
|---|---|---|
| 两个触发者同时到期 | `0→2` CAS，只有一个执行退款 | 无 |
| 释放时段失败 | 记日志，继续退款 | 时段锁定行 25 小时后被 `SlotReconcileJob` 复位（兼顾 24 小时拼场招募期） |
| 某笔退款失败 | `failGroup` 整个本地事务回滚，团回到招募中 | MQ 重试或 `groupExpireJob` 下一轮再处理；没有退款重试表 |
| 未支付成员订单取消失败 | 单条 CAS 0 行说明已被其他路径取消；DB 异常会让整个 `failGroup` 回滚 | 下一轮任务重试 |

## 6. 优惠券：Lua、消息与对账

`CouponService.claim`（`CouponService.java:112`）先查模板与活动时间，预热库存键，然后执行 `lua/coupon_claim.lua`。脚本在 Redis 单线程内完成：

```text
EXISTS 去重键 -> GET 库存 -> DECR 库存 -> SET 去重键（带 TTL）
```

返回值约定：`1` 成功，`0` 库存不足，`-1` 已领取，`-2` 库存键未预热。成功后再发 `T_COUPON_CLAIMED`，`CouponClaimedListener` 调 `onClaimed` 落库。

`onClaimed`（`CouponService.java:159`）先插 `t_user_coupon`，靠 `uk_template_user` 唯一键防重；插入成功后再执行 `remain_stock = remain_stock - 1`，条件带 `remain_stock > 0`。DB 扣减失败只记 error，不抛异常，避免消息无限重试。

| 失败点 | 处理 | 结果 |
|---|---|---|
| Lua 返回 `-1` | 抛 `COUPON_ALREADY_CLAIMED` | 用户看到已领取 |
| Lua 返回 `0` | 抛 `COUPON_STOCK_EMPTY` | 用户看到抢光 |
| Lua 返回 `-2` | 先预热再执行；仍失败则 system error | 活动刚开始可能短暂失败 |
| MQ 发送失败 | 删除去重键、库存 +1，抛异常 | Redis 回滚，用户可重试 |
| 消费重复 | 唯一键冲突，记 warn 后返回 | 不会重复发券 |
| DB 库存扣减 0 行 | 记 error，消息确认 | Redis 与 DB 不一致，等对账 |
| Redis 库存高于 DB | `coupon_reconcile.lua` 只向下修正 | 防超发 |
| Redis 库存低于 DB | 对账不会向上修正 | 可能少卖，当前接受 |

对账任务 `CouponStockReconcileJob` 每 10 分钟跑一次，先标记过期券，再用 Lua 原子地把 Redis 库存压到 DB 值以下。它只处理“Redis 偏高”的方向，因为超发比少卖更难补救。

## 7. 缓存：穿透、击穿与雪崩

### 场馆详情

`VenueService.getDetail`（`VenueService.java:113`）是 Cache-Aside：

| 步骤 | 行为 | 常量/代码 |
|---|---|---|
| 读详情 | 命中且反序列化成功直接返回 | `venue:info:{id}` |
| 读空值 | 命中 `venue:null:{id}` 返回 null | TTL 60 秒 |
| 未命中 | Redisson 锁 `venue:info:lock:{id}` 互斥重建 | 等待 3 秒、持有 10 秒 |
| 双重检查 | 拿到锁后再读一次缓存 | `VenueService.java:143` |
| 回填 | 详情 TTL 30 分钟 ±5 分钟随机 | `DETAIL_TTL_*` |
| 未抢到锁 | sleep 100ms 后重读，仍未命中查 DB | `VenueService.java:170` |

Redis 读失败、写失败、JSON 反序列化失败都只记 warn，按 miss 处理。缓存是加速层，DB 是事实来源；Redis 故障时接口变慢，但不应 5xx。

更新场馆、上下架、评价后调用 `evictVenueCache`（`VenueService.java:345`）删除详情与空值缓存。删除到下一次回填之间会读到旧数据，这是 Cache-Aside 的固有窗口；互斥锁只保证同一时刻一个线程重建，不保证所有请求拿到最新值。

### 时段日历

`SlotService.getCalendar`（`SlotService.java:210`）缓存原始时段列表，返回前过滤掉“今天已经开始”的时段。TTL 到该日期 23:59:59 再加 2 小时；过去日期和空结果 60 秒。锁位、确认、释放都会删日历缓存，并通过 `T_CALENDAR_EVICT` 做延迟双删。

### 热门榜

`VenueService.hot`（`VenueService.java:180`）读 `venue:hot:week` ZSet 的前 10 个场馆，再复用详情缓存回填。ZSet 由支付成功消息的消费者 `OrderPaidListener` 维护。消息丢失时榜单不会立刻更新，下一次支付或全量重建才会修正；没有独立的榜单对账任务。

## 8. 服务边界与拆分代价

六个模块的边界按业务能力划分，不按技术分层：

| 模块 | 边界 | 主要依赖 |
|---|---|---|
| `fitvenue-common` | 与业务无关的返回、异常、JWT、Feign 拦截器 | 无业务库 |
| `fitvenue-api` | 服务间契约，只有接口和 DTO | 无业务库 |
| `gateway-service` | 入口路由与边缘鉴权 | Nacos、JWT |
| `user-service` | 账号、资料、签到、信用分 | MySQL、Redis |
| `venue-service` | 场馆、场地、时段、搜索、评价、文件 | MySQL、Redis、ES、MinIO、MQ |
| `order-service` | 订单、支付、拼场、优惠券、核销 | MySQL、Redis、MQ、Seata |

按当前业务量，单体更简单：下单只涉及一个本地事务，调试只看一个进程。拆开是为了把 Seata、RocketMQ、Redis 锁、ES 搜索放到真实调用链里，代价是：

- 本地要起 4 个 JVM 和 10 个基础设施容器，8GB 内存起步。
- 跨服务调用多了超时、重试、幂等、补偿分支。
- 日志分散在四个进程，排查要串 traceId。
- Seata、RocketMQ、Nacos 都是额外运维对象，任何一个不可用都会影响部分链路。
- 数据一致性从“本地事务”变成“最终一致 + 对账”，需要接受短暂不一致。

如果重来做生产系统，会先做模块化单体，把订单、场馆、用户的边界在包结构里划清；等团队规模或流量真的需要独立部署时再拆。

## 9. 验证状态

项目包含 16 个单元测试类、50 个用例（`mvn test` 可离线重复执行），覆盖纯计算函数（动态定价、优惠券计价、签到连续天数、BCrypt）、安全与鉴权边界（JWT、`GlobalAuthFilter`、`AuthVerifyFilter`、文件上传 MIME 白名单）、基础设施（`GlobalExceptionHandler`、`MyMetaObjectHandler`、`FeignFallbackAutoConfiguration` 降级工厂）以及核心业务回归（`OrderService` 核销成团校验与 `afterCommit` 删码、`CouponService` 限流兜底与过期过滤、`SlotService` 过期时段拒绝、`AuthService`/`UserService` 边界校验）。

尚未覆盖的自动化验证：

- 跨服务下单、MQ 消费、缓存失效等全链路尚未编写 Testcontainers 自动化集成测试，目前依赖本地 Docker 全栈联调验证。
- 尚未做自动化的故障注入演练（如 Seata TC 宕机、RocketMQ 消息丢失、Redis 主从切换）。
- 未进行生产级压测，README 不列未经实测的 QPS、P95 或吞吐结论。
- 支付、退款为模拟实现，未接真实第三方支付渠道回调。

上述边界在 README 的“已知限制”中同步注明。

## 10. 附录：Feign 响应与错误码透传

服务间 Feign 接口统一返回 `Result<T>` 外壳。调用方不直接取 `getData()`，而是走 `JsonUtils.getData`：`code != 0` 时把远程的业务错误码与文案原样抛成 `BusinessException`，由本服务的 `GlobalExceptionHandler` 转成同结构响应。这样场馆侧的“时段刚被抢完”能一路传到订单侧和用户端，不会被当成成功继续往下走。

失败分支：

| 远程返回 | `JsonUtils.getData` 行为 | 调用方看到 |
|---|---|---|
| `code = 0` | 返回 `data` | 正常 |
| `code != 0` | 抛 `BusinessException(remote code, remote msg)` | 原始业务错误码与提示 |
| `result = null` | 抛 `REMOTE_ERROR` | 远程调用失败 |
| Feign 超时/连接失败 | 由 Feign 异常或 fallback 处理 | 订单侧的全局事务回滚 |

Feign 超时在 `application.yml` 里统一配置：连接 2 秒、读取 5 秒，预算小于 Redisson 用户锁租期 65 秒和 Seata 全局超时 60 秒，避免锁过期后远程调用才返回。

