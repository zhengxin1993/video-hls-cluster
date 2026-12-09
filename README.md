# 分布式视频 HLS 切片工程（video-hls-cluster）

一个按 **DDD 分层** 组织的分布式视频转切片服务：前端分片断点续传到 S3（默认 RustFS），
后端用 **Apache Pekko Cluster Sharding** 把每个视频任务交给集群中唯一一个实例处理，
用 **ByteDeco FFmpeg 7.1.1 自带二进制** 生成 h264 / h265 / av1 的多清晰度 HLS 切片，
提供同步/异步两套导入接口，配置界面可热更新 m3u8（相对路径 / 绝对路径）等全部运行时参数。

版本基线沿用 `java-ocr` / `pekko-ledger`：Java 21、Spring Boot 4.1.1、springdoc 3.1.1、Pekko 1.7.1。

## 许可与用途声明

- 本项目采用 **GNU General Public License v3.0 (GPL-3.0)** 授权，许可全文见 [`LICENSE`](LICENSE)。
- 本项目仅供合法用途使用，**不得用于任何非法用途**，包括但不限于未经授权访问、侵犯他人版权或隐私、传播违法内容、规避安全机制等；使用者须遵守所在司法辖区的法律法规。
- 因违反上述声明造成的任何后果，由使用者自行承担。

---

## 一、架构总览

```mermaid
flowchart LR
  UI[浏览器控制台] -->|分片上传| API[Spring Boot REST]
  API -->|S3 Multipart| S3[(RustFS / S3)]
  API -->|jobId 路由| SHARD[Pekko Cluster Sharding]
  SHARD --> ACTOR[VideoJobActor 唯一实例]
  ACTOR -->|下载/上传| S3
  ACTOR -->|ByteDeco ffmpeg| HLS[HLS 切片 + m3u8]
  REG[ZooKeeper / Consul / Nacos / static] -.动态注册与发现.-> API
  ACTOR -.完成回调.-> CB[callbackUrl]
  API --> DB[(SQLite 元数据<br/>可切 MySQL)]
```

### DDD 分层与模块

| 模块 | 层 | 职责 |
| --- | --- | --- |
| `video-domain` | 领域层 | 聚合（`UploadSession` / `TranscodeJob` / `AppConfig`）、值对象（`Rendition` / `HlsOptions` / `Resolution`）、领域服务（切片策略、一致性哈希）、仓储接口。仅依赖 provided 的 Swagger 注解元数据 |
| `video-application` | 应用层 | 端口（`ObjectStorage` / `VideoProcessor` / `JobScheduler` / `CallbackPublisher`）+ 用例（上传、导入、任务执行、配置、查询） |
| `video-infrastructure` | 基础设施层 | JDBC 仓储（SQLite/MySQL 方言自动识别）、S3/RustFS 适配器、ByteDeco FFmpeg、回调分发、Pekko Typed Actor 与 Sharding 网关 |
| `video-discovery` | 基础设施层 | Pekko Discovery SPI + 注册器：static / ZooKeeper / Consul / Nacos |
| `app` | 用户接口层 | Spring Boot 启动、yml→HOCON 桥接、集群自举、REST、Swagger、单页配置界面 |

**限界上下文**：上传上下文（断点续传）、转码切片上下文（任务 + 分片 + 产物）、配置上下文（运行时热配置）、集群成员上下文（注册发现）。

### record 独立包与 Swagger 备注

全部 **30 个 record** 已拆为一类一文件、按职责放入独立包，不再有 `AppDtos` / `ApiDtos` 之类的嵌套容器类。
每个 record 都有类级 `@Schema(description=...)`，每个组件都有字段级说明，常用字段还带 `example` / `requiredMode`：

| 包 | 内容 |
| --- | --- |
| `app.web.dto` | Web 请求/响应：`ImportRequest`、`RenditionDto`、`CallbackTestRequest`、`ErrorResponse` |
| `application.dto` | 应用层出入参：`UploadInitCommand/Result`、`ChunkUploadResult`、`UploadCompleteResult`、`UploadStatusResult`、`RenditionInput`、`ImportCommand`、`ImportAccepted`、`JobView` |
| `application.port` / `application.port.cluster` | `JobExecutionResult`、`StoredPart`、`VideoMetadata`；集群视图 `ClusterView` / `PeerView` / `PlacementView` |
| `application.service.internal` | 内部执行结果 `RenditionOutcome` |
| `domain.model.job` / `domain.model.upload` / `domain.event` | `HlsOptions`、`OutputArtifact`、`Rendition`、`Resolution`、`UploadPart`、领域事件 |
| `infrastructure.actor.protocol` | Pekko 实体消息 `Command` / `StartJob` / `ExecutionCompleted` |
| `app.config.discovery` | 静态发现地址 `Endpoint` |

`swagger-annotations-jakarta` 以 **provided** 在领域/应用/基础设施模块引入，只提供编译期注解元数据；
运行时由 app 的 springdoc 依赖提供，不破坏分层。启动后 `/v3/api-docs` 可见 23 个带中文描述的 schema，
`/swagger-ui.html` 可直接查看字段备注与示例。

---

## 二、关键设计

### 1. 每个视频均匀分布且不重复切片

- 真正的 **Pekko Cluster Sharding**（不同于 pekko-ledger 的进程内取模）：`EntityTypeKey<video-job>`，`entityId = jobId`。
  Pekko 保证同一 entityId 在集群内只有一个实体，因此**同一视频不可能被两个节点同时切片**。
- 分片数 `app.cluster.shard-count = 32`（远大于实例数），Pekko 把 shard 均匀分配到节点；
  新增/退出节点时 shard 自动再平衡。
- 数据库 `slice_task(job_id, rendition_id)` 主键 + insert-ignore 是跨节点幂等的最终防线
  （SQLite 用 `INSERT OR IGNORE`，MySQL 用 `INSERT IGNORE`，由 `SqlDialect` 自动选择）：
  即使重复投递，也只有第一个节点能拿到任务。
- 输出对象键确定：`hls/jobs/{jobId}/{renditionId}/index.m3u8`、`seg-%05d.ts`；
  已成功且产物齐全的任务直接复用，不重新编码。
- `/api/cluster/placement` 用 160 虚拟节点的一致性哈希给出 videoId 归属与 1000 个样例 key 的分布，便于验证均匀性。

### 2. 断点续传

`POST /api/uploads/init` → `POST /{uploadId}/chunks/{index}` → `POST /{uploadId}/complete`：

- 服务端使用 S3 Multipart Upload，`uploadId` / 每个 part 的 ETag 落库（默认 SQLite，可切 MySQL）。
- `fileHash + fileSize` 相同会恢复未完成会话，并从 S3 `ListParts` 反向对齐进度，服务重启也不丢。
- 相同 `index + checksum` 重复提交直接返回原 ETag，分片不会重复写。
- 同一文件已完整上传过可用 `VideoAsset.checksum` 秒传。

### 3. 同步 / 异步导入

| 接口 | 行为 |
| --- | --- |
| `POST /api/videos/import` | 等待切片完成，直接返回 `{success, jobId, message, outputs[]}` |
| `POST /api/videos/import/async` | 入参增加 `callbackUrl`，立即返回 `jobId`；完成后 POST 同结构 JSON |

回调带 HMAC-SHA256 签名（`X-Video-Hls-Signature: sha256=<hex>`，签名内容为 `timestamp + "." + body`），
支持超时、指数退避重试；失败也回调（`success=false`），避免调用方永久等待。

**assetId 与 jobId 一致**：这两个 ID 是同一个业务标识，不再由导入接口随机生成新 jobId。
上传初始化可传 `assetId` 自定义（留空自动生成 UUID），导入时可传 `jobId`，但必须与 `assetId` 一致；
只传其中一个时另一个自动取相同值。ID 只允许字母、数字、`_ . -`，长度 1~128，且以字母/数字开头，
因为它同时用于对象键与 Pekko entityId。自定义 ID 不允许与历史 `video_asset.asset_id` 重复：
上传初始化与合并完成时都会查重，最终由 `saveIfAbsent` 原子写入兜底，并发冲突会明确报错而不是静默覆盖。

### 4. m3u8 相对路径 / 绝对路径

- `RELATIVE`：分片 URI 只写文件名，播放器按 m3u8 所在目录解析。
- `ABSOLUTE`：后处理把每个分片 URI 与 `EXT-X-KEY` 的 `URI=` 改写为 `baseUrl + 对象前缀 + 文件名`，
  适配跨桶、CDN 或独立域名；`baseUrl` 为空时配置保存会直接报错。

---

## 三、配置界面（/）

单页控制台包含：上传并切片、配置、集群、处理状态、任务五个页签。上传页一次完成「分片上传 → 自动切片生成 HLS」，不再需要先上传再复制 assetId。**用户提到的 m3u8 配置在「配置 → m3u8 默认模板」**，
可设置分片时长、播放列表长度、路径模式（relative/absolute）、baseUrl、分片格式（ts/fMP4）、master playlist、AES-128、编码器预设与 CRF。

补充的、原需求未明确但工程必须有的配置项：

| 分组 | 补充项 | 原因 |
| --- | --- | --- |
| 对象存储 | endpoint / region / bucket / AK / SK / path-style / publicBaseUrl（留空用预签名 URL）/ 预签名有效期 / 自动建桶 | RustFS 需 path-style；私有桶不要把 publicBaseUrl 填成本机地址，否则直链会 AccessDenied；有公网只读域名时才填固定域名 |
| 上传 | 分片大小（1~128MB；<5MB 自动走暂存对象聚合）、最大文件、最大分片数、允许扩展名、会话 TTL、是否强制 fileHash | 防止超大文件与失效会话堆积；小分片先 `putObject` 落 S3，`complete` 时聚合成 ≥5MB 的 part |
| 转码 | 每节点并发任务、每任务并发档位、ffmpeg 线程模式（auto/fixed）、固定线程数、CPU 比例、预留核数、临时目录、重试次数/退避、最多档位数、成功后删源、同步超时 | auto 模式按 CPU 在两层并发间分配 ffmpeg 线程，避免 Pekko 外层与 ffmpeg 内层同时按满核启动造成超配 |
| 回调 | 超时、重试次数/退避倍数、签名字段、默认密钥、是否强制 HTTPS | 保证回调可验证、可重试 |
| m3u8 | H.264/H.265/AV1 预设、CRF、AES-128 密钥 URI | 不同编码器参数不通用 |
| 分片策略 | strategy（默认 `weighted_average` 加权平均，可选 `least_shards` / `round_robin`）、rebalanceThreshold、maxSimultaneousRebalance、loadWeight | 加权平均按各节点正在处理的视频数调整分片分配；策略对象常驻，每次分配读最新配置，保存即生效 |
| 集群 | workerParallelism（`app.cluster.worker-parallelism`，默认 4，范围 1~64） | 单节点执行 ffmpeg/S3 阻塞任务的 worker 线程数；界面保存后直接调整 `ThreadPoolExecutor`，无需重启。yml 值仅在首次初始化时写入 `app_config.cluster`，之后以界面值为准 |
| 集群（只读） | provider / serviceName / remoting 地址 / 分片数 | 这些是启动参数，改动需重启，界面明确标注 |

「处理状态」页签展示集群当前处理任务数、正在处理的视频数，以及每个节点的处理任务数、视频数、负载百分比和繁忙(BUSY)/空闲(IDLE)/离线(OFFLINE)状态，每 5 秒自动刷新。
任务开始时写入 `job_execution` 租约表，结束（成功或失败）立即释放；这张表同时作为加权分片策略的负载输入，因此多 JVM 节点共享同一份状态时统计和策略一致。

**ffmpeg 线程预算**：外层并发 = `workerParallelism × maxConcurrentRenditions`；auto 模式下每路 ffmpeg 的编码线程数 =
`(可用 CPU - cpuReserveCores) × ffmpegCpuRatio / 100 / 外层并发`，最小 1。命令行通过 `-threads N` 传给 ffmpeg，
配置页「转码执行」下方实时显示本节点算出的线程预算；`fixed` 模式则直接使用 `ffmpegThreadsPerProcess`。
这里不使用 `maxConcurrentJobsPerNode` 作为硬限制：它当前只用于加权分片与负载容量展示，真正控制节点执行并发的是 `workerParallelism`。

运行时配置存共享的 `app_config` 表（SQLite/MySQL 均可），保存后立即在本节点生效。
S3/RustFS 连接参数放在 `application.yml` 的 `app.storage`（可用 `S3_ENDPOINT` / `S3_ACCESS_KEY` / `S3_SECRET_KEY` 等环境变量覆盖），
**仅在首次初始化（库中无配置）时写入 `app_config.storage`**；之后以界面保存值为准，重启不再覆盖，也避免了多实例同时启动时的 revision 乐观锁冲突。
注册中心与端口仍在 yml，界面只读展示。

**多实例配置同步**：配置保存后通过 Pekko `DistributedPubSub` 向主题 `video-config-changed` 广播 `config-changed:<revision>` 字符串；
各节点收到后按 revision 单调比较，只在更新时从共享库 reload，并同步调整本节点 worker 线程池。广播只带版本号不带全量配置，避免大消息与序列化兼容问题。
风险兜底：消息丢失/节点晚加入时由每 5 秒的 revision 轮询补上（`ConfigRefreshScheduler`）；乱序与重复消息因 revision 比较天然幂等；
广播发送失败不会让已落库的配置回滚；发布者自身收到消息也因 revision 相同被忽略。并发保存仍由 `app_config.revision` 乐观锁保护，后提交者会收到 409 而非静默覆盖。

---

## 四、数据库：SQLite 默认 / MySQL 可切换

**测试与本地开发默认用 SQLite**（零外部依赖，项目根目录 `data/video-hls.db`；jar 从 `app/target` 启动时相对路径为 `../../data/video-hls.db`）；生产或多实例共享元数据时切到 MySQL。
方言不是手填开关：`SqlDialect.detect(DataSource)` 从 JDBC 连接元数据识别 SQLite / MySQL（含 MariaDB），
仓储与建表共用同一方言对象，避免 profile 与 URL 配错。

**SQLite 仅允许单节点启动**：`ClusterBootstrapper` 在注册自己之前先查询注册中心；如果本节点方言为 SQLite，
且发现非自身的实例（host+管理端口不同），会直接抛出 `IllegalStateException` 终止启动，不会降级成本地集群。
这是为了防止每个节点各用一份 SQLite 文件，导致 `app_config`、任务租约、上传会话和分片负载信息不一致。
处理方式是切换到共享 MySQL，或先清理注册中心里的残留实例后再以 SQLite 单节点启动；SQLite 单节点或 MySQL 多节点均不受影响。

```bash
# 默认：SQLite，直接运行，不需要数据库服务
java -jar video-hls-cluster.jar

# 切换 MySQL（可与注册中心 profile 叠加）
docker compose --profile mysql up -d
java -jar video-hls-cluster.jar --spring.profiles.active=mysql
# MySQL + Nacos
java -jar video-hls-cluster.jar --spring.profiles.active=mysql,nacos
```

`application-mysql.yml` 中的环境变量（均有本地默认值）：

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `VIDEO_DB_URL` | `jdbc:mysql://127.0.0.1:3306/video_hls?...` | JDBC URL，可换成任意 MySQL/MariaDB 兼容地址 |
| `VIDEO_DB_USER` / `VIDEO_DB_PASSWORD` | `video` / `video` | 与 docker-compose 中的账号一致 |
| `VIDEO_DB_POOL_SIZE` | `16` | Hikari 最大连接数（SQLite 默认为 4） |
| `VIDEO_DB_DRIVER` | `com.mysql.cj.jdbc.Driver` | 一般无需改动 |
| `VIDEO_DB_INIT_SQL` | `SET time_zone = '+08:00'` | MySQL 连接初始化；SQLite 默认为 `PRAGMA busy_timeout=10000` |

差异由方言层吸收，业务代码无感知：

| 场景 | SQLite | MySQL |
| --- | --- | --- |
| 建表 | `CREATE TABLE IF NOT EXISTS` | 同语句 + `ENGINE=InnoDB DEFAULT CHARSET=utf8mb4` |
| 幂等索引 | `CREATE INDEX IF NOT EXISTS` | 查 `information_schema.STATISTICS` 后按需 `CREATE INDEX` |
| 更新插入 | `ON CONFLICT(...) DO UPDATE SET x=excluded.x` | `ON DUPLICATE KEY UPDATE x=VALUES(x)` |
| 跳过重复 | `INSERT OR IGNORE` | `INSERT IGNORE` |
| 连接级设置 | `PRAGMA journal_mode=WAL` / `busy_timeout` | 无需 PRAGMA |

建表在启动时幂等执行，**不需要手工导入 DDL**。多实例务必共用同一个 MySQL 库；
每实例各用一份 SQLite 文件会导致上传会话/任务元数据不共享。
切库不会自动迁移已有 SQLite 数据（上传记录、任务与配置需在目标库重新生成）。
MariaDB 也可直接使用同一 profile（产品名识别为 MySQL 方言）。

---

## 五、注册中心配置（yml 一键切换）

```yaml
app:
  cluster:
    discovery:
      provider: consul   # config | zookeeper | consul | nacos（默认 consul）
      service-name: video-hls-cluster
      consul:
        host: 127.0.0.1
        port: 8500
```

默认使用本机 Consul（`127.0.0.1:8500`），可用 `/Users/apple/Tools/consul/start-consul.sh start` 启动单实例 agent。
Web UI：<http://127.0.0.1:8500/ui>。也可以用 `CONSUL_HOST` / `CONSUL_PORT` 覆盖地址。

| provider | 发现实现 | 注册实现 | 启用方式 |
| --- | --- | --- | --- |
| `config` | Pekko 内置静态列表 | 不注册 | `DISCOVERY_PROVIDER=config`，无注册中心的纯本地开发 |
| `zookeeper` | `ZookeeperServiceDiscovery`（Curator） | 临时 znode `{basePath}/{service}/{host:port}_{uuid}` | `--spring.profiles.active=zk` |
| `consul` | 官方 `pekko-discovery-consul` | `PUT /v1/agent/service/register`，带 `system:` tag | 默认；或 `--spring.profiles.active=consul` 显式声明 |
| `nacos` | `NacosServiceDiscovery`（OpenAPI） | OpenAPI 注册 + 定时心跳 + 停机注销 | `--spring.profiles.active=nacos` |

也可用环境变量直接覆盖，例如：
`DISCOVERY_PROVIDER=nacos NACOS_SERVER_ADDR=http://127.0.0.1:8848 java -jar ...`

启动时 `ClusterBootstrapper` 先通过 Discovery 查询同伴并做 SQLite 多节点启动保护，再注册自己，
随后取排序后的最小地址作为 seed 入群；所有节点得到相同 seed，避免分裂；单节点则自动入群自身。

---

## 六、构建与运行

```bash
# JDK 21 + Maven 3.9+
cd /Volumes/XS2000/person/video-hls-cluster
mvn clean package -DskipTests

# 产物：app/target/video-hls-cluster.jar + app/target/lib/（ByteDeco 原生库外置）
# 注意：必须从 app/target 启动，才能找到外置 ./lib；
# 数据/临时目录固定在项目根 data/ 与 work/，mvn clean / IDE Rebuild 删除 target 也不会丢。
cd app/target
java -jar video-hls-cluster.jar

# 需要依赖服务时（MySQL 按需追加 --profile mysql）
docker compose --profile storage --profile nacos up -d
java -jar video-hls-cluster.jar --spring.profiles.active=nacos

# 使用 MySQL 元数据库
docker compose --profile storage --profile mysql up -d
java -jar video-hls-cluster.jar --spring.profiles.active=mysql
```

**多实例**（同一台机器示例）：

```bash
# 实例 1
SERVER_PORT=8080 REMOTING_PORT=25520 ADVERTISE_PORT=8080 java -jar video-hls-cluster.jar --spring.profiles.active=nacos
# 实例 2
SERVER_PORT=8081 REMOTING_PORT=25521 ADVERTISE_PORT=8081 java -jar video-hls-cluster.jar --spring.profiles.active=nacos
```

启动后：

- 控制台：<http://localhost:8080/>
- Swagger：<http://localhost:8080/swagger-ui.html>
- 健康检查：<http://localhost:8080/actuator/health>

> ByteDeco 的 `ffmpeg-platform` 包含 ffmpeg 可执行文件与各平台原生库；
> 启动时自动解压到 `~/.javacpp/cache/` 并放在同一目录，无需系统安装 ffmpeg。
> 若要用自定义 ffmpeg，设置 `FFMPEG_EXECUTABLE=/path/to/ffmpeg`。
> 运行时会探测实际可用编码器：ByteDeco 构建通常提供 `h264_videotoolbox` / `libopenh264`、
> `hevc_videotoolbox`、`libsvtav1` / `libaom-av1`；有 libx264/libx265 时优先使用。

---

## 七、接口示例

```bash
# 1) 初始化上传（fileHash 可选，用于续传/秒传）
curl -X POST localhost:8080/api/uploads/init -H 'Content-Type: application/json' \
  -d '{"fileName":"demo.mp4","fileSize":12345678,"contentType":"video/mp4","fileHash":"<sha256>","chunkSizeMb":8,"assetId":"demo-video-001"}'

# 2) 逐片上传（index 从 0 开始）
curl -X POST localhost:8080/api/uploads/<uploadId>/chunks/0 -F 'chunk=@part0.bin'

# 3) 完成，得到 assetId
curl -X POST localhost:8080/api/uploads/<uploadId>/complete

# 4) 同步导入：三档清晰度
curl -X POST localhost:8080/api/videos/import -H 'Content-Type: application/json' -d '{
  "assetId":"<assetId>",
  "jobId":"<assetId>",
  "renditions":[
    {"id":"r1080","width":1920,"height":1080,"codec":"h264","bitrateKbps":4000},
    {"id":"r720","width":1280,"height":720,"codec":"h265"},
    {"id":"r480","width":854,"height":480,"codec":"av1"}
  ],
  "hls":{"segmentSeconds":6,"playlistSize":0,"pathMode":"ABSOLUTE",
         "baseUrl":null,"segmentFormat":"ts","masterPlaylist":true}
}'
# 返回：{"success":true,"jobId":"...","message":"ok","outputs":[{renditionId, resolution, codec, m3u8Url, masterM3u8Url, segmentCount}]}
# m3u8Url / masterM3u8Url 形如 http://127.0.0.1:8080/api/hls/{jobId}/{rendition}/index.m3u8，不含签名参数

# 5) 异步导入：增加 callbackUrl
curl -X POST localhost:8080/api/videos/import/async -H 'Content-Type: application/json' -d '{
  "assetId":"<assetId>","jobId":"<assetId>","renditions":[{"id":"r720","width":1280,"height":720,"codec":"h264"}],
  "callbackUrl":"https://example.com/hooks/video","callbackSecret":"my-secret"
}'
```

其他接口：`GET /api/uploads/{id}`、`DELETE /api/uploads/{id}`、`GET /api/jobs/{id}`、
`GET /api/jobs/{id}/outputs`、`GET /api/cluster/{info,peers,placement,workload,discovery}`、
`PUT /api/config/{storage,upload,transcode,sharding,cluster,callback,hls}`、`POST /api/config/{storage/test,callback/test}`。

`GET /api/jobs` / `GET /api/jobs/{id}` 的 `JobView` 会带 `sourceUrl`（源视频临时预签名地址，有效期同 `storage.presignExpirySeconds`），控制台任务列表的「在线看」即使用它。

对外返回的 `m3u8Url` 是**无签名参数的参考地址**（`app.playback.base-url` 控制前缀，默认 `http://127.0.0.1:${SERVER_PORT:8080}`，可用 `PLAYBACK_BASE_URL` 覆盖）。本服务提供 `GET /api/hls/{jobId}/master.m3u8`、`GET /api/hls/{jobId}/{renditionId}/{file}` 作为参考入口，内部从 RustFS 读取。

`pathMode=ABSOLUTE` 时，写进 m3u8 的分片、密钥和 master 地址优先使用请求里的 `hls.baseUrl`（CDN / 公网只读域名）拼接；`baseUrl` 留空时才回退到 `ObjectStorage.downloadUrl`（配置了 `storage.publicBaseUrl` 就用它，否则用预签名 URL）。因此 m3u8 文件本身是通用的，不依赖生成它的这个服务。`RELATIVE` 时保持相对文件名；本服务的代理接口也作为兼容入口保留。

---

## 八、测试与验证

```bash
mvn test
```

已包含：领域策略（档位规范化、幂等判定）、一致性哈希分布、m3u8 相对/绝对 URI 重写、
三种 provider 的 yml→HOCON 映射，以及**真实调用 ByteDeco ffmpeg 生成测试视频并切出 ≥2 个 ts 分片**的集成测试。

**数据库测试默认使用内存 SQLite**（`SqliteRepositoryTest`，覆盖建表幂等、上传分片 upsert、
`insertSliceTaskIfAbsent` 竞态幂等、配置 revision 乐观锁、asset 去重）。
同一套断言也可用真实 MySQL 跑：默认跳过，设置环境变量后启用，建议使用独立测试库：

```bash
VIDEO_TEST_MYSQL_URL='jdbc:mysql://127.0.0.1:3306/video_hls_test?useSSL=false&allowPublicKeyRetrieval=true' \
VIDEO_TEST_MYSQL_USER=video VIDEO_TEST_MYSQL_PASSWORD=video mvn test
```

实测验证（macOS arm64 / JDK 21）：

- `mvn -o clean package` 全绿：22 个用例通过，MySQL 的 5 个用例在未设置环境变量时跳过；
- 打包后启动 5.4s，Pekko remoting 与 cluster 正常 Join，Sharding 启动；
- 启动日志确认使用 ByteDeco 自带 ffmpeg，识别到 H264/H265/AV1 三种可用编码器；
- `/actuator/health`、`/api/config`、`/api/cluster/info`、`/api/cluster/discovery`、`/` 均返回 200。
