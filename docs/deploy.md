# 本地部署与排错

本文按“基础设施 → Nacos 配置 → 后端 → 前端”的顺序说明本地启动。所有命令都在仓库根目录执行，Shell 以 Git Bash 为例。

## 前置条件

| 依赖 | 版本 | 检查命令 |
|---|---|---|
| JDK | 17 | `java -version` |
| Maven | 3.9 或使用 `./mvnw` | `mvn -v` |
| Node.js | 22.18+ | `node -v` |
| Docker Desktop | Compose v2 | `docker compose version` |
| 内存 | 建议 8GB 以上 | Docker Desktop → Settings → Resources |

首次启动需要拉取 MySQL、Redis、Nacos、RocketMQ、Seata、Elasticsearch、Sentinel、XXL-Job、MinIO 的镜像。MinIO 镜像由本地 Dockerfile 构建，构建阶段会从 GitHub Releases 下载固定版本二进制。

## compose 服务与端口

文件：`docker/docker-compose.yml`。所有容器在 `fitvenue-net` 网络内，服务名可直接作为主机名。

| 服务 | 镜像 | 宿主机端口 | 用途 |
|---|---|---|---|
| `mysql` | `mysql:8.0.36` | 3307 → 3306 | 四个库：`fitvenue_user`、`fitvenue_venue`、`fitvenue_order`、`xxl_job` |
| `redis` | `redis:7.2` | 6379 | 缓存、锁、库存、签到 BitMap |
| `nacos` | `nacos/nacos-server:v2.4.3` | 8848、9848、9849 | 注册中心与共享配置 |
| `rocketmq-namesrv` | `apache/rocketmq:5.3.1` | 9876 | NameServer |
| `rocketmq-broker` | `apache/rocketmq:5.3.1` | 10911、10909 | Broker，配置见 `docker/rocketmq/broker.conf` |
| `seata` | `seataio/seata-server:2.0.0` | 8091 | AT 事务协调器 |
| `elasticsearch` | `elasticsearch:8.11.4` | 9200 | 场馆全文检索 |
| `sentinel-dashboard` | `bladex/sentinel-dashboard:1.8.0` | 8858 | 流控面板 |
| `xxl-job-admin` | `xuxueli/xxl-job-admin:2.4.1` | 8085 → 8080 | 调度中心 |
| `minio` | 本地构建 `fitvenue/minio:RELEASE.2025-09-07T16-13-09Z` | 9000、9001 | 对象存储，9001 是控制台 |
| `minio-init` | `minio/mc:RELEASE.2025-08-13T08-35-41Z` | 无 | 可选，`--profile minio` 时初始化 bucket |

MySQL 的初始化脚本挂在 `docker/mysql/init`，容器第一次创建数据目录时按文件名顺序执行。XXL-Job 的执行器与任务也在这组 SQL 里预置，正常启动后不需要手工建任务。

## 启动顺序

### 1. 启动基础设施

```bash
docker compose -f docker/docker-compose.yml build minio
docker compose -f docker/docker-compose.yml up -d
```

把 MinIO 单独构建再启动，是为了避开部分 Compose 版本在 `up -d --build` 完成构建后卡住的问题。首次构建 MinIO 会下载约 106MB 的二进制，耗时取决于网络。查看状态：

```bash
docker compose -f docker/docker-compose.yml ps
```

等 `fitvenue-mysql` 显示 `healthy`，并确认 6379、8848、9876、8091、9200、8085、9000 可以访问，再继续下一步。RocketMQ Broker 依赖 NameServer，Seata 与 XXL-Job 启动会慢一些，给它们半分钟。

### 2. 推送 Nacos 共享配置

```bash
bash docker/nacos/push-config.sh
```

脚本把 `docker/nacos/fitvenue-shared.yaml` 推到 `DEFAULT_GROUP`，dataId 为 `fitvenue-shared.yaml`。Nacos 未开启鉴权，脚本直接走 OpenAPI。确认配置可读：

```bash
curl "http://127.0.0.1:8848/nacos/v1/cs/configs?dataId=fitvenue-shared.yaml&group=DEFAULT_GROUP"
```

返回内容里应包含 `fitvenue.auth.secret` 与 `inner-token`。

### 3. 构建并启动后端

```bash
mvn -q -DskipTests install
```

四个服务各开一个终端：

```bash
java -jar user-service/target/user-service-1.0.0.jar
java -jar venue-service/target/venue-service-1.0.0.jar
java -jar order-service/target/order-service-1.0.0.jar
java -jar gateway-service/target/gateway-service-1.0.0.jar
```

也可以在 IDEA 里运行 `UserApplication`、`VenueApplication`、`OrderApplication`、`GatewayApplication`。启动顺序建议 user → venue → order → gateway：网关放在末尾启动，路由目标已经注册到 Nacos，前端第一次请求不容易打到空实例。

服务日志默认输出到控制台。用命令行运行时，XXL-Job 执行器日志写到 `./logs/xxl-job/venue` 与 `./logs/xxl-job/order`。

### 4. 启动前端

```bash
cd fitvenue-web
npm ci
npm run dev
```

Vite 监听 5173，`/api` 代理到 `http://127.0.0.1:8080`。打开 `http://127.0.0.1:5173`，用 `admin / 123456` 或 `demo / 123456` 登录。

### 5. 初始化 MinIO bucket（可选）

上传场馆图片前需要 bucket。宿主机装了 `mc`：

```bash
MC=mc bash docker/minio-init.sh
```

没有 `mc` 时用容器：

```bash
docker compose -f docker/docker-compose.yml --profile minio run --rm minio-init
```

容器方案需要能拉取 Docker Hub 的 `minio/mc` 镜像；镜像加速器不可达时会失败，此时优先在宿主机安装 `mc`。

只浏览、下单、支付时不需要这一步。

## 常见问题

### 3306 与 3307 冲突

compose 把 MySQL 映射到宿主机 3307，是因为不少开发机的 3306 已被本地 MySQL 占用。三个业务服务的 `spring.datasource.url` 也写的是 3307。

如果 3307 也被占用，改 `docker-compose.yml` 的端口映射，同时改 user/venue/order 三个 `application.yml` 的 JDBC URL。只改一边会导致服务连不上库。Windows 下可以先看谁占了端口：

```bash
netstat -ano | findstr :3307
```

### Docker 内存不足

Elasticsearch 与 RocketMQ Broker 各占 512MB 堆，Nacos 上限 512MB，再加上 MySQL、Seata、XXL-Job、MinIO、Sentinel，8GB 是建议下限。容器被 OOM kill 时，`docker compose ps` 会看到实例反复重启，`docker compose logs <service>` 里常见 `Killed` 或 JVM 内存分配失败。

优先在 Docker Desktop 的 Resources 里调大内存；机器内存不够时，可以临时停掉 Elasticsearch 与 Sentinel，场馆列表与下单不依赖它们，但搜索和流控面板会不可用。

### MinIO 镜像与二进制

MinIO 社区版归档后，`dl.min.io` 的旧版本地址返回 410，镜像源也可能拉不到。仓库改为在 `docker/minio-local/Dockerfile` 里从 GitHub Releases 下载：

```text
https://github.com/minio/minio/releases/download/RELEASE.2025-09-07T16-13-09Z/minio.linux-amd64.RELEASE.2025-09-07T16-13-09Z
```

当前 Dockerfile 只取 linux/amd64。网络受限时，可以手动下载同名文件放到 `docker/minio-local/minio`，再构建：

```bash
chmod +x docker/minio-local/minio
docker build -t fitvenue/minio:RELEASE.2025-09-07T16-13-09Z docker/minio-local
docker compose -f docker/docker-compose.yml up -d minio
```

`docker/minio-local/minio` 约 106MB，已在 `.gitignore` 中忽略，不要提交。

### Nacos 配置没有加载

三个业务服务和网关都写了 `spring.config.import: optional:nacos:fitvenue-shared.yaml`。`optional:` 的含义是 Nacos 不可用时服务仍能启动，并使用本地默认值；这也会让“配置没推上去”看起来像启动成功。

按顺序检查：

1. `curl "http://127.0.0.1:8848/nacos/v1/cs/configs?dataId=fitvenue-shared.yaml&group=DEFAULT_GROUP"` 是否返回 YAML。
2. 启动日志里有没有 `fitvenue-shared.yaml` 的加载记录。
3. 改过 Nacos 配置后，服务是否重启或触发刷新。

JWT secret 与 inner token 在本地 `AuthProperties` 里有同名默认值，所以配置没加载时登录仍可能成功，但网关与业务服务必须使用同一份密钥，跨服务调用才不会 401。

### MySQL 初始化脚本只在第一次启动执行

`docker-entrypoint-initdb.d` 只在数据目录为空时执行。`mysql-data` 卷已经存在时，改 SQL 不会自动重跑。

需要重建演示数据时，最直接的办法是删卷重来：

```bash
docker compose -f docker/docker-compose.yml down -v
docker compose -f docker/docker-compose.yml up -d
```

`down -v` 会删除 MySQL、Redis、ES、MinIO 的卷，本地数据全部丢失。只想补表或补数据时，用客户端连 3307 手动执行对应 SQL，别删卷。

### XXL-Job 里没有任务

任务定义在 `docker/mysql/init/04-xxl-job.sql`。如果 MySQL 卷是旧版本初始化的，任务表可能没有这批记录。可以手动执行该 SQL，或者按上一条删卷重建。执行器启动后会自动注册到 `fitvenue-venue`、`fitvenue-order` 两个分组。

### 前端 5173 打不开接口

先确认网关 8080 已启动，再确认 Vite 代理配置没有被改。浏览器直接访问 8101/8102/8103 会出现跨域，前端统一走 5173 的 `/api` 代理。

### 查看日志与停止

```bash
docker compose -f docker/docker-compose.yml logs -f mysql
docker compose -f docker/docker-compose.yml logs -f rocketmq-broker
docker compose -f docker/docker-compose.yml down
```

`down` 保留卷，下次启动数据还在；`down -v` 连卷一起删。
