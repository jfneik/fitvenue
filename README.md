# FitVenue 悦动场馆

Sports venue booking platform built with Spring Cloud Alibaba and Vue 3.

面向城市运动场馆的预约与拼场平台：查场馆、选时段、下单支付、拼场成团、核销评价。

[![CI](https://github.com/jfneik/fitvenue/actions/workflows/ci.yml/badge.svg)](https://github.com/jfneik/fitvenue/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-17-orange?style=flat-square)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.2-6DB33F?style=flat-square)
![Spring Cloud Alibaba](https://img.shields.io/badge/Spring_Cloud_Alibaba-2023.0.3.2-1677FF?style=flat-square)
![Vue](https://img.shields.io/badge/Vue-3-42B883?style=flat-square)
![MySQL](https://img.shields.io/badge/MySQL-8-4479A1?style=flat-square)
![License](https://img.shields.io/badge/License-MIT-yellow?style=flat-square)

> [!NOTE]
> 个人作品，未部署到公网。按下方“快速开始”在本地启动；演示账号 `admin / 123456`（管理员）、`demo / 123456`（普通用户）。

![FitVenue 演示：搜索场馆、选择时段、下单支付](docs/images/demo.gif)

## 这个项目是什么

FitVenue 是一个面向城市运动场馆的预约平台。用户按城市、关键词或当前位置找场馆，查看某块场地某天的时段与价格，选时段下单；也可以发起拼场，由多人分摊费用。管理端维护场馆、场地和图片，查看订单，用核销码确认到场。

做这个项目，是想把课堂上分开讲的分布式事务、缓存、消息队列和网关串成一条能跑通的业务链，而不是停留在单个 CRUD 接口。项目按用户、场馆、订单拆服务，跨服务下单走 Seata AT，场次库存在 Redis 和 MySQL 各有一道闸，超时关单和拼场退款交给 RocketMQ 延迟消息与 XXL-Job 兜底。

技术目标有三个：模块边界清晰，服务之间只通过 `fitvenue-api` 的 Feign 契约通信；关键链路的失败分支有补偿，不假设远程调用一定成功；纯计算逻辑有单元测试，构建和前端打包能在 CI 里重复执行。支付目前是模拟实现，没有接真实支付渠道。

## 功能

### 用户端

| 功能 | 入口 | 说明 |
|---|---|---|
| 场馆发现 | `/api/venue/page`、`/hot`、`/nearby`、`/search` | 城市与关键词筛选，ES 全文检索，Redis GEO 查附近场馆 |
| 场馆详情与评价 | `/api/venue/{id}`、`/api/review/venue/{venueId}` | 详情缓存、评价分页、发表评价（需已核销订单） |
| 时段与价格 | `/api/court/{courtId}/slots` | 按日查看时段，周末与 17:00–22:00 高峰动态定价 |
| 下单与支付 | `/api/order`、`/{orderNo}/pay`、`/{orderNo}/cancel` | 幂等键、用户锁、Seata 锁位、模拟支付、延迟关单 |
| 拼场 | `/api/group/ongoing`、`/{groupNo}`、`/api/order/group/{groupNo}/join` | AA 份额、成员支付进度、到期未成团自动退款 |
| 优惠券与个人中心 | `/api/coupon/templates`、`/claim`、`/api/user/me`、`/checkin` | Lua 领券、签到 BitMap、连续打卡天数 |

### 管理端

| 功能 | 入口 | 说明 |
|---|---|---|
| 场馆管理 | `/api/admin/venue`、`/api/admin/venue/{id}/status/{status}` | 新增、编辑、上下架，变更后失效详情缓存 |
| 场地管理 | `/api/admin/court` | 新增场地，时段由 `SlotGenerationService` 启动预热与每日任务共同生成 |
| 图片上传 | `/api/admin/venue/{venueId}/image` | 存 MinIO，按扩展名白名单映射安全 MIME 与大小校验 |
| 订单查询 | `/api/admin/order/page` | 分页与状态筛选 |
| 核销 | `/api/admin/order/verify` | 6 位核销码校验（拼场须已成团），CAS 推进 2→3，事务提交后删码并加信用分 |

## 界面预览

| 用户端 | 管理端 |
|---|---|
| ![首页](docs/images/01-home.png) | ![管理后台](docs/images/07-admin.png) |
| ![场馆详情](docs/images/02-venue-detail.png) | ![下单支付](docs/images/03-order-pay.png) |
| ![我的订单](docs/images/04-my-orders.png) | ![拼场大厅](docs/images/05-groups.png) |
| ![个人中心](docs/images/06-profile.png) | |

## 架构

```mermaid
flowchart LR
  Web["fitvenue-web<br/>Vue 3 + Vite"] --> Gateway["gateway-service<br/>:8080"]
  Gateway --> User["user-service<br/>:8101"]
  Gateway --> Venue["venue-service<br/>:8102"]
  Gateway --> Order["order-service<br/>:8103"]
  User --> MySQL[("MySQL<br/>:3307")]
  Venue --> MySQL
  Order --> MySQL
  User --> Redis[("Redis<br/>:6379")]
  Venue --> Redis
  Order --> Redis
  Venue --> ES[("Elasticsearch<br/>:9200")]
  Venue --> MinIO[("MinIO<br/>:9000")]
  Order --> MQ[("RocketMQ<br/>:9876")]
  Venue --> MQ
  Order --> Seata[("Seata<br/>:8091")]
  Venue --> Seata
  Gateway -.-> Nacos[("Nacos<br/>:8848")]
  User -.-> Nacos
  Venue -.-> Nacos
  Order -.-> Nacos
```

| 模块 | 职责 |
|---|---|
| `fitvenue-common` | 统一返回与异常、JWT、用户上下文、MyBatis-Plus 公共配置、Feign 拦截器 |
| `fitvenue-api` | Feign 接口、跨服务 DTO 与 `FeignFallbackAutoConfiguration` 降级自动装配 |
| `gateway-service` | 路由、JWT 边缘鉴权、CORS、`/inner/**` 隔离、traceId |
| `user-service` | 注册登录、JWT 签发、资料、签到 BitMap、信用分 |
| `venue-service` | 场馆/场地/时段、Lua 锁位、ES 搜索、GEO、MinIO、评价 |
| `order-service` | 下单、模拟支付、取消、延迟关单、拼场、优惠券、核销 |

请求链路：浏览器请求先到 `gateway-service:8080`，网关完成白名单判断与 JWT 校验，再按 `lb://fitvenue-*` 转发到 user/venue/order，业务服务读写各自的 MySQL 库，并按需访问 Redis、RocketMQ、Elasticsearch、MinIO 和 Seata。

## 核心链路

### 下单与支付

```mermaid
sequenceDiagram
  autonumber
  participant B as 浏览器
  participant G as gateway-service
  participant O as order-service
  participant V as venue-service
  participant R as Redis
  participant D as MySQL
  participant M as RocketMQ
  B->>G: POST /api/order
  G->>O: 转发（JWT 已校验）
  O->>R: SETNX 幂等键 + Redisson 用户锁
  O->>V: /inner/slots/batch 取价格快照
  O->>D: 写订单、明细、拼场团（本地分支）
  O-->>M: 本地提交后投递延迟关单消息
  O->>V: /inner/slots/lock（Lua 预扣 + DB CAS）
  Note over O,V: Seata AT 全局事务，任一步失败整体回滚
  O-->>B: orderNo + payAmountCents
  B->>O: POST /api/order/{orderNo}/pay
  O->>D: 支付流水 + CAS 1→2
  O->>V: /inner/slots/confirm
  O-->>M: 支付成功事件
```

订单库和场馆库是两个数据源，本地事务覆盖不到场馆锁位，所以 `OrderService.createOrder` 用 `@GlobalTransactional` 把订单写入和 `VenueService.lockSlots` 放进同一个全局事务。Redis 锁位不归 Seata 管，回滚后可能留下孤儿锁：锁定位有 35 分钟 TTL，`SlotReconcileJob` 每 30 分钟再清理一次。

支付时先插入 `t_payment_record`，再用 `WHERE status = 1` 的 CAS 把订单改成已支付；流水是凭证，状态改失败会整体回滚。直订支付成功后确认时段；拼场在满员时确认。支付事件 `OrderPaidMsg` 只影响热度统计，发送失败不会让支付接口报错。

### 拼场超时退款

```mermaid
sequenceDiagram
  autonumber
  participant B as 浏览器
  participant O as order-service
  participant G as GroupService
  participant M as RocketMQ
  participant J as XXL-Job
  participant V as venue-service
  participant D as MySQL
  B->>O: 发起拼场下单
  O->>G: createGroupForOrder（joined_num=0，计算 expireAt）
  G-->>M: 提交后投递团到期延迟消息
  B->>O: 成员加入并支付
  O->>G: onMemberPaid（CAS joined_num+1）
  alt 满员
    G->>G: CAS 团状态 0→1
    G->>V: confirmSlots（整包时段 1→2）
  else 到期未满员
    M->>G: GroupDelayCloseListener
    J->>G: groupExpireJob 兜底扫描
    G->>D: CAS 团状态 0→2
    G->>V: releaseSlots
    G->>D: 已支付订单 2→5 + 退款流水
    G->>D: 未支付成员订单 1→4
  end
```

团创建时就把 `expireAt` 写进 `t_booking_group`，并在本地事务提交后投递延迟消息；`GroupDelayCloseListener` 消费到期消息，`groupExpireJob` 每 5 分钟扫一次到期团。

`GroupService.failGroup` 先用 `WHERE status = 0` 的 CAS 抢占处理权，抢不到直接返回，退款逻辑只跑一次。已支付订单走 `2→5` 并写一条退款流水，未支付成员订单走 `1→4` 并退券；时段释放失败只记日志，由 `SlotReconcileJob` 兜底。

## 设计取舍

### 跨服务下单：Seata AT + Redis 孤儿锁兜底

下单要同时写订单库和锁场馆时段，两个库不在一个本地事务里。只靠本地事务，可能出现订单已建、时段没锁住，或者时段锁住、订单回滚后没人释放。

`OrderService.createOrder` 用 `@GlobalTransactional` 发起全局事务，`VenueService.lockSlots` 通过数据源代理加入 AT 分支。锁位本身是“Redis Lua 预扣 + MySQL CAS”，Redis 只挡无效请求，最终是否锁住以 DB 的 `status` 为准。

代价是 Seata TC 成为下单链路的单点，TC 不可用时下单直接失败；AT 全局锁也会放大冲突。Redis 不受 Seata 管理，所以用 35 分钟 TTL 和 `SlotReconcileJob` 做最终清理，这段时间内是最终一致，不是实时一致。

### 并发下单：幂等键、用户锁和状态机 CAS

用户双击、网络重试、支付与超时关单同时到达，都会制造重复订单或状态覆盖。只在 Controller 判重不够，因为两个请求可能同时读到“未支付”。

第一道是 `requestId` 的 `SETNX`，10 分钟内同一请求只受理一次；第二道是 Redisson 用户锁，等待 3 秒、租期 65 秒，把同一用户的并发下单串行化；第三道是状态机 CAS，支付、取消、关单都带 `WHERE status = 当前状态`，影响行数为 0 就按业务异常返回。

用户锁让同一用户的多次下单排队，牺牲一点吞吐换正确性。幂等键只保留 10 分钟，超过窗口的重复请求仍可能创建新单；前端需要把 409/业务错误展示清楚，不能静默重试。

### 延迟关单：RocketMQ 延迟消息 + 消费幂等

未支付订单会占住时段，只靠定时扫表，关单时间会受扫描周期影响，时段被多占几分钟。

订单本地事务提交后投递延迟消息，延时取 `fitvenue.order.pay-timeout-minutes`；`OrderDelayCloseListener` 收到后调用 `closeIfUnpaid`，先拿订单锁，再 CAS 关单、释放时段、退券。`OrderTimeoutJob` 每 5 分钟扫一次超时单，作为消息丢失的兜底。

消息可能重复，也可能在 Seata 回滚后留下“幽灵消息”。`closeInTx` 对订单不存在、状态已非待支付两种情况直接返回，靠状态判断做幂等。兜底任务有 5 分钟间隔，极端情况下时段会多占几分钟，这是可接受的延迟。

### 优惠券：Lua 原子扣减 + MQ 异步落库 + 对账

领券是典型的“库存少、请求集中”场景。先在 Java 里查库存再扣减，会有竞态；直接打 MySQL 行锁，会把领券接口的耗时绑在数据库上。

`CouponService.claim` 把“查去重键、查库存、DECR、写去重键”放进 `coupon_claim.lua`，在 Redis 单线程内原子完成。预扣成功后发 `CouponClaimedMsg`，`onClaimed` 用 `uk_template_user` 唯一键防重，再扣 DB 库存；消息发送失败会把 Redis 库存加回去并删除去重键。

用户收到的是“已受理”，不是“已落库”，DB 写入由消费者完成。`CouponStockReconcileJob` 每 10 分钟用 `coupon_reconcile.lua` 只向下修正 Redis 库存，防止超发；DB 扣减失败只记日志，不阻塞领券，缺口靠对账和后续排查处理。

### 缓存：空值、随机 TTL 和互斥重建

场馆详情是读多写少的热点，直接查库会把压力压到 MySQL；不存在的 id 反复请求会穿透缓存；同一热点 key 过期时，大量请求会一起回源。

`VenueService.getDetail` 用 Cache-Aside：详情缓存 30 分钟 ±5 分钟随机 TTL，空结果写 60 秒空值缓存，未命中时用 Redisson 锁互斥重建，拿到锁后双重检查。Redis 读失败、反序列化失败都按 miss 处理，降级查库，不让缓存故障放大成接口 5xx。

更新场馆、上下架、评价后调用 `evictVenueCache` 删除详情与空值缓存。删除后到下一次回填之间会读到旧数据，这是 Cache-Aside 的固有窗口；锁只保证同一时刻一个线程重建，不保证所有请求都拿到最新值。

### 为什么拆成微服务（以及它的代价）

按现在的业务量，单体更合适：一张订单表、一个事务就能完成下单，调试和部署都简单。拆成六个模块、四个 JVM 服务，本地启动要同时拉起 MySQL、Redis、Nacos、RocketMQ、Seata、ES、XXL-Job、MinIO、Sentinel，8GB 内存是起步。

拆分的目的不是证明微服务更好，而是把分布式事务、缓存一致性、消息幂等、网关鉴权这些机制放到真实调用链里跑一遍。用户、场馆、订单的边界相对清楚，适合用来练手；每个服务可以独立改配置、独立重启，也方便观察故障传播。

代价很直接：跨服务调用多了网络失败分支，Seata 和 RocketMQ 都是额外运维对象，日志分散在四个进程，排查一个问题要串多个 traceId。如果重来做生产系统，我会先做模块化单体，等团队和流量真的需要时再拆。

更细的失败分支、状态码和代码位置见 [docs/design.md](docs/design.md)。

## 快速开始

前置条件：JDK 17、Maven 3.9（或直接用仓库里的 `mvnw`）、Node.js 22.18+、Docker Desktop（Compose v2），建议给 Docker 至少 8GB 内存。

```bash
# 1. 启动基础设施（首次会构建 MinIO 镜像并下载二进制）
docker compose -f docker/docker-compose.yml build minio
docker compose -f docker/docker-compose.yml up -d

# 2. 推送 Nacos 共享配置
bash docker/nacos/push-config.sh

# 3. 构建后端，然后各开一个终端启动四个服务
mvn -q -DskipTests install
java -jar user-service/target/user-service-1.0.0.jar
java -jar venue-service/target/venue-service-1.0.0.jar
java -jar order-service/target/order-service-1.0.0.jar
java -jar gateway-service/target/gateway-service-1.0.0.jar
```

前端另开一个终端：

```bash
cd fitvenue-web
npm ci
npm run dev
```

打开 `http://127.0.0.1:5173`。也可以在 IDEA 里分别运行 `UserApplication`、`VenueApplication`、`OrderApplication`、`GatewayApplication`，效果相同。

| 服务 | 地址 |
|---|---|
| 前端 | `http://127.0.0.1:5173` |
| 网关 | `http://127.0.0.1:8080` |
| user-service | `http://127.0.0.1:8101` |
| venue-service | `http://127.0.0.1:8102` |
| order-service | `http://127.0.0.1:8103` |
| MySQL | `127.0.0.1:3307` |
| Redis | `127.0.0.1:6379` |
| Nacos | `http://127.0.0.1:8848` |
| RocketMQ NameServer | `127.0.0.1:9876` |
| Seata | `127.0.0.1:8091` |
| Elasticsearch | `http://127.0.0.1:9200` |
| XXL-Job | `http://127.0.0.1:8085/xxl-job-admin` |
| MinIO Console | `http://127.0.0.1:9001` |
| Sentinel | `http://127.0.0.1:8858` |

演示账号：`admin / 123456`（管理员）、`demo / 123456`（普通用户），数据来自 `docker/mysql/init/01-user.sql`。

图片上传需要 MinIO bucket。基础设施起来后执行一次：

```bash
MC=mc bash docker/minio-init.sh
```

没有宿主机 `mc` 时，可以用 compose 里的初始化容器（需要能拉取 Docker Hub 的 `minio/mc` 镜像）：

```bash
docker compose -f docker/docker-compose.yml --profile minio run --rm minio-init
```

这一步是可选的，不传图片不影响场馆浏览、下单和支付。更细的启动顺序与排错见 [docs/deploy.md](docs/deploy.md)。

## 接口文档

Knife4j 只在三个业务服务里配置，网关没有聚合文档：

- user-service：`http://127.0.0.1:8101/doc.html`
- venue-service：`http://127.0.0.1:8102/doc.html`
- order-service：`http://127.0.0.1:8103/doc.html`

## 测试

```bash
mvn test
```

当前 16 个测试类、50 个用例，全部为离线可重复执行的单元测试（不依赖外部 MySQL、Redis 或 RocketMQ）：

| 模块 / 测试类 | 覆盖内容 |
|---|---|
| `fitvenue-common`（4 个测试类） | `JwtUtilTest`、`AuthVerifyFilterTest`、`GlobalExceptionHandlerTest`、`MyMetaObjectHandlerTest` |
| `fitvenue-api`（1 个测试类） | `FallbackFactoryTest`（Feign 降级 fail-fast 与异常日志） |
| `gateway-service`（1 个测试类） | `GlobalAuthFilterTest`（路径规范化防绕过、伪造头剥离、内部接口隔离） |
| `user-service`（4 个测试类） | `AuthServiceTest`、`UserServiceTest`（信用分边界防溢出）、`CheckinCalculatorTest`、`BcryptHashGeneratorTest` |
| `venue-service`（3 个测试类） | `SlotPriceCalculatorTest`、`SlotServiceTest`（过去时段拦截）、`FileServiceTest`（扩展名→安全 MIME 映射） |
| `order-service`（3 个测试类） | `CouponDiscountCalculatorTest`、`CouponServiceRegressionTest`、`OrderServiceRegressionTest`（核销成团校验与 `afterCommit` 删码） |

跨服务集成测试尚未纳入自动化门禁：Seata 下单、MQ 消费与缓存双删目前通过本地 Docker 全栈联调验证。

## 项目结构

```text
fitvenue/
├── fitvenue-common/     # 统一返回、异常、JWT、用户上下文、Feign 拦截器
├── fitvenue-api/        # Feign 接口与跨服务 DTO
├── gateway-service/     # 路由、JWT 边缘鉴权、内部接口隔离
├── user-service/        # 注册登录、资料、签到、信用分
├── venue-service/       # 场馆、场地、时段、搜索、评价、文件上传
├── order-service/       # 订单、支付、拼场、优惠券、核销、定时任务
├── fitvenue-web/        # Vue 3 用户端与管理后台
├── docker/              # compose、MySQL 初始化、Nacos 配置、MinIO 构建
└── docs/                # 部署与设计说明
```

## 已知限制

| 限制 | 说明 |
|---|---|
| 支付是模拟的 | `PaymentRecord.channel` 固定为 `MOCK`，没有真实支付渠道、回调与签名校验 |
| 单机部署 | compose 每个组件只起一个实例，没有集群、副本和故障转移 |
| 前端无自动化测试 | 没有 Vitest 或 Playwright 用例，页面靠手工点 |
| 缺少自动化集成测试 | 50 个单元测试覆盖核心逻辑、鉴权与回归分支，跨服务链路尚未接入 Testcontainers 集成测试 |
| 没有线上压测 | 没有 QPS、P95、容量数据，README 不写性能结论 |
| MinIO 首次构建需要联网 | Dockerfile 从 GitHub Releases 下载固定版本二进制，离线环境需先放入 `docker/minio-local/minio` 再构建 |
| 演示数据是虚构的 | 场馆、场地、评价、优惠券均来自初始化 SQL，不代表真实商户 |
| 鉴权密钥是演示值 | `docker/nacos/fitvenue-shared.yaml` 的 JWT secret 与 inner token 仅用于本地，生产必须替换 |

## Roadmap

- [ ] 用 Testcontainers 补 MySQL、Redis、RocketMQ 的集成测试
- [x] 前端构建分包优化（Vite / Rolldown `codeSplitting.groups` 拆分第三方依赖）
- [ ] 接入真实支付回调，补退款对账与幂等
- [ ] 用 Micrometer + Prometheus 暴露下单、支付、锁位指标

## License

[MIT](LICENSE) © 2026 jfneik
