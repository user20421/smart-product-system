# 后续开发计划

## 当前状态

- `user-service`：统一管理后台用户、普通会员、登录鉴权和收货地址，端口 `8082`。
- `catalog-service`：统一管理商品、分类、品牌和 SPU/SKU，端口 `8081`。搜索支持 MySQL 与 Elasticsearch 双模式，默认均为 `elasticsearch`，可显式设置 `SEARCH_BACKEND=mysql`；ES 模式通过 RabbitMQ 同步搜索索引，Outbox 默认每批 500 条。每 30 分钟统一选择 3 个 SPU，全部 SKU 打 7 折，活动接口为 `/api/open/promotions/current`。
- `order-service`：统一管理购物车、订单、模拟支付、超时取消、发货、确认收货和售后，端口 `8087`；下单、订单明细写入和购物车清理使用同一个本地事务。系统自动生成智能物流与唯一运单号，会员可按商品和数量申请整单或部分退款，管理员按整份申请审批。
- `inventory-service`：独立负责库存预占、释放、支付后扣减和售后按量回补，端口 `8083`；库存流水与售后单号保证回补幂等，累计回补不超过原扣减数量。
- `catalog-api`、`user-api`、`inventory-api` 提供 Feign 调用契约，`smart-product-common` 提供通用技术能力，均为 JAR 模块。
- `common-test` 提供统一的集成测试资源生命周期：默认复用开发容器，每个测试类使用独立 MySQL 数据库及账号、Redis 前缀、RabbitMQ Virtual Host 及账号、Elasticsearch 索引、Nacos 配置组和 MinIO 桶；测试结束后自动清理，超过 24 小时的异常残留由后续测试清理。
- 数据库：会员与地址归入 `smart_product_system`，购物车与订单归入 `smart_product_order`；旧会员库和购物车库保留为迁移备份。
- 用户角色：仅保留一个固定管理员账号 `admin` 和多个普通会员，不开放新增管理员；`V6` 迁移删除 `viewer` 账号、角色及其权限关联，既有历史迁移脚本保持不变。
- 超时取消：RabbitMQ TTL + 死信队列触发取消，数据库定时扫描兜底，状态 CAS 和库存流水保证幂等。
- 履约售后：已支付订单由管理员一键发货，会员确认收货后申请售后；可退数量扣除已退和审核中数量，审批通过执行模拟退款并按量回补库存，审批拒绝不产生退款或库存变化；重复申请、审核及退款保持幂等。
- 搜索消费：ES 更新成功后才记录消费标记；使用商品更新时间作为 ES 外部版本号，旧更新和旧删除不会覆盖新数据。ES 启动时自动为 MySQL 中的全部商品生成最新事件，补齐索引。
- Outbox：ES 模式通过 RabbitMQ publisher confirms/returns 等待 Broker 确认，Nack、路由返回或超时进入重试，不提前标记 `PUBLISHED`；MySQL 模式直接查询最新商品数据，不生成搜索事件。
- 限时抢购与缓存：同一时间窗口内所有用户看到相同商品，使用固定种子保证选品稳定；下单保存活动单价快照，售后按实付价退款。Redis 缓存当前活动，空结果短缓存防穿透、互斥锁防击穿、TTL 抖动与错峰重建防雪崩，商品变更时清理当前活动缓存；普通商品不统一加缓存。
- Feign：保留连接/读取超时和一次有限重试，熔断与限流统一使用 Sentinel `1.8.9`；订单服务使用 Spring Cloud CircuitBreaker Sentinel 实现，Gateway 使用 Sentinel WebFlux 适配器。
- Sentinel：Dashboard 监听本机 `8858`，规则通过 Nacos `SENTINEL_GROUP` 持久化；登录与注册接口默认限流 `5 QPS`，库存服务按异常比例熔断。本地容器及客户端默认关闭，按需启用；`prod` 默认启用客户端。
- 安全：生产跨域地址通过 `FRONTEND_ORIGINS` 配置，Gateway 增加安全响应头，内部接口禁止外部访问；生产 Feign 请求日志关闭，本地 Sentinel Actuator 仅用于调试。
- 支付恢复：定时恢复超时处于 `PAYING` 的订单，使用稳定的恢复请求号幂等完成支付。
- 内部安全：`/api/internal/**` 统一校验服务凭证，API 模块通过 Feign 拦截器自动携带；本地服务与 Nacos 注册地址默认使用 `127.0.0.1`。
- 图片存储：默认通过 `catalog-service` 保存到本机持久化目录，支持 JPG、PNG、WebP，单张最大 5MB；使用真实图片校验、UUID 对象名和路径穿越防护，通过 `/api/open/files/**` 读取。默认目录为 `D:/code/javaproject/smart-product-data/storage`，MinIO 保留为可选实现，可通过 `STORAGE_ENABLED=false` 关闭客户端。
- 生产配置：六个服务均提供 `application-prod.yml`，数据库、中间件地址和凭证通过环境变量注入，`prod` 不加载 `local` 种子数据。
- 可观测性：使用 SkyWalking OAP/UI `10.4.0`、Java Agent `9.8.0` 和 Logstash Encoder `8.1`；本地日志包含 TID，生产日志输出带 TraceId 的 JSON，遥测数据保存到 Elasticsearch 的 `smart-product` 命名空间。SkyWalking 容器与 Agent 均为按需启用。
- 自动化测试：后端全量 `clean verify` 覆盖 MySQL 与 ES 搜索、MQ 联动、游标分页、订单履约与售后、库存回补、活动统一选价与缓存并发、Redis 短期状态、Sentinel 和 Gateway；另有 MinIO 实际上传测试按需启用。前端 25 个 Playwright 测试覆盖商城与会员游标翻页、身份权限、后台导航、订单履约售后、抢购和会员 AI。
- 前端 API 路径和页面代码保持兼容，后台管理、商城、会员中心、购物车、结算、订单和支付页面均可用。
- 已验证商品及 SKU 图片上传、替换、商城显示、本地存储重启后图片内容一致、路径穿越拒绝、ES 故障重试、旧事件覆盖、路由不可用时重试、支付中断恢复、Feign 熔断及半开恢复；发货、确认收货、整单/部分退款、重复审批、库存回补和真实 HTTP 履约售后闭环也已验证；临时测试数据已清理，现有会员及订单已保留。
- 抢购活动已通过真实 HTTP 完整链路验证：同窗口统一展示 3 个商品，活动价下单、支付、自动发货、确认收货、按实付价部分退款及重复审批均正确；验证数据已清理，库存已恢复。

## 工程原则

1. **数据正确**：MySQL 为权威数据源，写操作具备事务、幂等、状态校验和并发控制。
2. **允许故障**：关键数据持久化，MQ 有确认、重试、死信和补偿，MySQL 主从有监控和备份，Redis、ES 按场景安全降级。
3. **保护系统**：外部调用设置超时，使用 Sentinel 限流、熔断和控制并发，保护数据库回源流量。
4. **可发现、可恢复**：具备日志、告警、对账和失败记录，保留人工恢复入口。假设存在运维身份，可查看日志、重启服务或数据库、修改 Nacos 配置并确认恢复。
5. **安全执行**：认证授权不能绕过；AI 复用传统业务逻辑，写操作先确认，执行时重新校验权限和业务状态。
6. **逐步建设**：采用简单成熟的方案，先完成可靠闭环，再通过测试和故障演练逐步扩展。
7. **适度压测**：日常以 40 个虚拟用户、每人 50 次请求（2000 次/轮）作为基准；优化前后使用相同场景对比，更高档位仅用于探索瓶颈，异常时及时降档或停止。
8. **适时提交与推送**：完成边界清晰且经过验证的改动后及时提交并推送，提交前运行相关构建和测试，推送前确认分支与远程状态；保持提交可读、变更可追踪，敏感配置不入库。

## 后续开发顺序

1. 后续按需评估普通商品缓存、更多性能优化和长时间连续运行的专项压测；新增缓存时继续同步设计穿透、击穿和雪崩防护。

## 恢复开发

1. 在后端目录执行 `docker compose up -d` 启动基础设施，默认启动 MySQL、Redis、RabbitMQ、Nacos 和 Elasticsearch，不启动 MinIO、SkyWalking 和 Sentinel；已有容器也可用 `docker compose start` 启动。Seata 已移除，当前业务不依赖 Seata。
2. 直接使用 `java -jar <可执行JAR路径>` 启动六个业务服务，例如 `java -jar catalog-service/target/catalog-service-0.0.1-SNAPSHOT.jar`。商品服务默认使用 Elasticsearch 搜索，设置 `SEARCH_BACKEND=mysql` 时切换为 MySQL；也可执行 `bash deploy/search/start-catalog.sh`，由脚本根据 `SEARCH_BACKEND` 自动启停 ES，设置 `SEARCH_BACKEND=elasticsearch` 时启用 ES。
3. 需要 SkyWalking 时，执行 `docker compose --profile observability up -d skywalking-oap skywalking-ui`，再执行 `bash deploy/skywalking/prepare-agent.sh` 准备 Agent `9.8.0`，使用 `bash deploy/skywalking/start-with-agent.sh <服务名> <可执行JAR路径>` 启动需要追踪的服务。
4. 在前端目录执行 `npm run dev`。
5. 后台入口：`http://127.0.0.1:5173/admin/login`，商城入口：`http://127.0.0.1:5173/storefront`。
6. 会员注册入口：`http://127.0.0.1:5173/member/register`，购物车入口：`http://127.0.0.1:5173/cart`，订单入口：`http://127.0.0.1:5173/orders`。
7. 本地唯一管理员：`admin / Admin@123456`；普通会员通过注册页面创建账号，不再提供 viewer。
8. 订单支付时限默认 `PT15M`，可通过 `ORDER_PAYMENT_TIMEOUT` 调整，通过 `ORDER_EXPIRATION_SCAN_DELAY_MS` 调整数据库兜底扫描周期。
9. 支付恢复默认扫描 1 分钟未更新的 `PAYING` 订单，可通过 `ORDER_PAYMENT_RECOVERY_STALE_AFTER` 和 `ORDER_PAYMENT_RECOVERY_SCAN_DELAY_MS` 调整。
10. 内部服务凭证通过 `INTERNAL_SERVICE_TOKEN` 配置，监听地址通过 `SERVER_ADDRESS` 配置，Nacos 注册地址通过 `NACOS_DISCOVERY_IP` 配置。
11. 本地图片存储默认 `STORAGE_TYPE=local`、`STORAGE_ENABLED=true`、`STORAGE_LOCAL_DIR=D:/code/javaproject/smart-product-data/storage`、`STORAGE_PUBLIC_BASE_URL=/api/open/files`。MinIO 默认不启动，需要对象存储时设置 `STORAGE_TYPE=minio`，并执行 `docker compose --profile minio up -d minio`。需要停止图片功能时设置 `STORAGE_ENABLED=false`。
12. 对象存储通过 `STORAGE_TYPE`、`STORAGE_LOCAL_DIR`、`STORAGE_ENABLED`、`STORAGE_ENDPOINT`、`STORAGE_ACCESS_KEY`、`STORAGE_SECRET_KEY`、`STORAGE_BUCKET` 和 `STORAGE_PUBLIC_BASE_URL` 配置。本地模式只需目录、开关、桶名和公开访问前缀，MinIO 模式使用其余连接配置。
13. SkyWalking UI：`http://127.0.0.1:18088`，Agent 默认上报到 `127.0.0.1:11800`，可通过 `SW_AGENT_NAME` 和 `SW_AGENT_COLLECTOR_BACKEND_SERVICES` 调整。
14. 需要 Sentinel 时，执行 `docker compose --profile sentinel up -d sentinel`，并在启动 Gateway 和订单服务时设置 `SENTINEL_ENABLED=true`。Dashboard：`http://127.0.0.1:8858`，默认账号 `sentinel / sentinel`；规则文件位于 `deploy/sentinel/rules`，对应 Nacos 的 `SENTINEL_GROUP`。

## 本机容器部署演练

- 后端共用 `deploy/docker/backend.Dockerfile`，按模块传入可执行 JAR，使用 Java 21 和非 root 用户运行；Nacos 日志目录及权限已在镜像中配置。
- 前端使用 `../smart-product-ui/deploy/docker/frontend.Dockerfile` 多阶段构建，Nginx 配置位于 `../smart-product-ui/deploy/nginx.conf`，支持 Vue 路由回退、静态资源缓存及 `/api` 反向代理。
- 本机演练使用 `local` 配置，复用现有数据库和演示数据，容器间通过服务名连接。默认启动 MySQL、Redis、RabbitMQ、Nacos、五个后端及前端，共 11 个容器；MinIO、SkyWalking 和 Sentinel 不启动，应用设置 `STORAGE_TYPE=local`、`STORAGE_ENABLED=true` 和 `SENTINEL_ENABLED=false`。Seata 已从编排中移除。
- 修改 Java 代码后先在 PowerShell 执行 `./mvnw.cmd -DskipTests package` 生成可执行 JAR。
- 启动指定基础设施：`docker compose up -d mysql redis rabbitmq nacos`。
- 构建并启动全部应用：`docker compose -f compose.yaml -f compose.deploy.yaml up -d --build`。需要 ES 时，额外添加 `-f compose.search.yaml --profile search`，启用后共 12 个容器。
- 查看状态：`docker compose -f compose.yaml -f compose.deploy.yaml ps`；查看单个容器日志：`docker logs --tail 100 <容器名>`。
- 默认通过 DaoCloud 拉取 Java、Node 和 Nginx 基础镜像；可分别用 `BACKEND_BASE_IMAGE`、`NODE_BASE_IMAGE`、`NGINX_BASE_IMAGE` 改为其他镜像源，Dockerfile 中保留对应官方镜像的默认值。
- 商城入口仍为 `http://127.0.0.1:5173/storefront`，Gateway 为 `http://127.0.0.1:8080`。已验证活动商品、ES 搜索、管理员登录以及普通会员注册和会员中心；演练会员为 `deploy_user / Deploy@123456`。

## 开发测试数据

- `deploy/dev-data/rebuild.py` 使用 Docker 中的 MySQL 和 Python 标准库生成关联完整的数据。默认生成 12000 个商品及 SKU、100 个会员、20000 笔订单、18000 笔支付、2000 条售后和 52668 条库存流水，足够进行深分页及常规性能验证。
- 重建前自动备份四个业务数据库到 `deploy/dev-data/backups`，该目录不提交 Git。脚本只清理和重建 `DEV-` 前缀及保留 ID 段的数据，不清空原有账号和业务数据。
- 开发会员账号为 `dev_member_001` 至 `dev_member_100`，密码统一为 `Admin@123456`，仅用于本地测试。

```powershell
python deploy/dev-data/rebuild.py backup
python deploy/dev-data/rebuild.py rebuild
python deploy/dev-data/rebuild.py verify
python deploy/dev-data/rebuild.py cleanup
```

- `seed` 会跳过备份，仅用于已经完成备份后的快速重建。可通过 `--products`、`--orders`、`--members` 调整规模，脚本内置上限避免本机数据量失控。
- `verify` 校验商品、订单、支付、售后、库存数量、孤儿记录、负库存及库存流水对账，任何异常都应先处理再压测。

## 本地压测基准

- 日常优化统一使用只读接口 `GET /api/open/products/search/cursor?pageSize=10`，先以 10 个虚拟用户各请求 20 次热身，再以 **40 个虚拟用户各请求 50 次，共 2000 次请求/轮**。优化前后保持接口、用户数和请求数一致，并记录吞吐量、平均响应、P95、错误率和本机负载。
- 2026-12-30 分档实测结果：20/1000 用户与请求数为 380.68 req/s、30/1500 为 419.77 req/s、50/2500 为 672.85 req/s、80/4000 为 622.51 req/s、100/5000 为 800.14 req/s、150/7500 为 807.41 req/s，各档错误率均为 0%。150 用户平均响应升至 175.04ms、P95 为 203.81ms，已出现吞吐平台与延迟增长。
- 50 用户连续三轮错误率均为 0%，吞吐量为 672.85、757.63、861.49 req/s，P95 为 98.72、75.41、77.14ms。后续 40 用户三轮对比错误率同样为 0%，吞吐量为 889.22、912.83、882.92 req/s，P95 降至 49.68、50.26、57.93ms，因此将 40 用户调整为日常基准。50 及更高档位仅用于探索瓶颈，错误率超过 1%、P95 超过 3000ms 或本机明显卡顿时停止升档。

## 分页设计

- 商城使用 `GET /api/open/products/search`，会员订单使用 `GET /api/orders`，统一返回 `records`、`total`、`pageNum`、`pageSize`、`pages`。前端公共 `PaginationBar.vue` 提供总数、页码、上下页、每页条数和指定页跳转，筛选后回到第 1 页。
- `GET /api/open/products/search/cursor` 与 `GET /api/orders/cursor` 保留用于加载更多或长列表，返回 `records`、`nextCursor` 和 `hasMore`；ES 使用 `search_after`，游标绑定查询条件，以时间和 ID 稳定排序。
- 公开页码接口最多访问 10000 条结果，后台最多访问 100000 条，超出时返回 `PAGE_TOO_DEEP`，提示增加关键字、时间或状态筛选。
- 商品、订单、售后、库存现货和流水的 MySQL 页码查询使用延迟关联：先通过索引取当前页 ID，再回表读取当前页完整记录，避免深页读取大量宽行。库存现货不再一次返回全部数据。
- 商品库通过 `V12`、`V13` 增加排序及逻辑删除分页索引，订单库通过 `V6`、`V7` 增加同类索引。真实 `EXPLAIN` 已确认商品和订单深页子查询使用索引扫描，内层 `filesort` 已消除。
- MySQL 商城总数使用 5 秒 Redis 短缓存，商品或 SKU 变更通过版本号使旧缓存立即失效；Redis 故障时直接查询 MySQL。页码模式保留总数，游标模式不执行 `COUNT(*)`。

## Redis 与降级

- 本地 Redis 配置 `maxmemory=64mb`、`maxmemory-policy=allkeys-lru`，容器上限 192MB；AOF 持久化保持开启。重点监控 `used_memory`、`evicted_keys` 和缓存命中率，频繁淘汰时再评估升到 128MB。
- AI 对话历史和指代上下文使用 30 分钟 TTL，待确认操作使用 Redis Hash 与 Lua CAS，确认、取消、过期、替换和退出登录均按状态流转；终态记录保留 1 小时。Redis 故障后需要重新生成确认预览，不直接执行写操作。
- 分类和品牌公共缓存使用 30 分钟加随机 TTL，后台修改在事务提交后失效。抢购缓存继续使用短 TTL、抖动和互斥锁，且只加载 3 个候选活动商品，避免万级数据下全量加载。
- Redis 故障时公共数据与抢购查询回源 MySQL，Sentinel 资源 `catalog:mysql:public`、`catalog:mysql:promotion` 限制回源流量，已验证阈值触发、HTTP 429、Nacos 动态规则和恢复。认证、锁和关键写操作继续由数据库约束与状态校验兜底。

## 配置边界与 Nacos 发布

- 各模块的 `application.yml` 只保留稳定框架配置、本地安全默认值和环境变量占位；`application-local.yml` 管理本地非敏感差异，Nacos 地址、端口和命名空间由本地启动环境提供。
- 数据库、Redis、RabbitMQ、JWT、内部服务凭证和模型 API Key 均通过环境变量注入，不写入 Nacos 模板或提交新的明文凭据。本地已有默认值仅供开发使用。
- `deploy/nacos/config/local` 与 `deploy/nacos/config/prod` 保存非敏感运维配置，包括搜索后端、订单恢复参数、AI 模型参数、会话时长和 Gateway 超时。两个环境必须使用不同的 Nacos 命名空间，`prod` 发布时必须显式设置 `NACOS_NAMESPACE`。
- `local` 使用 `optional:nacos`，允许离线启动；`prod` 开启 `spring.cloud.nacos.config.fail-fast=true`，配置中心不可用时阻止服务带错误配置启动。
- Sentinel 规则位于 `deploy/sentinel/rules`，发布到 `SENTINEL_GROUP` 并支持动态下发。搜索后端、定时任务表达式、条件 Bean 和模型客户端等配置修改后需要重启对应服务，不能当作实时开关使用。
- 每项配置只保留一个主要来源；修改前先确认它属于启动配置、Nacos 运维配置还是环境凭据，并记录是否需要重启。

发布本地配置：

```powershell
python deploy/nacos/publish.py --profile local
```

发布生产配置：

```powershell
$env:NACOS_NAMESPACE = '生产命名空间ID'
python deploy/nacos/publish.py --profile prod
```

脚本只发布配置，不读取或上传环境凭据；Nacos 需要认证时使用 `NACOS_USERNAME`、`NACOS_PASSWORD`，服务地址使用 `NACOS_SERVER_ADDR`。

## 生产配置

- 通过 `SPRING_PROFILES_ACTIVE=prod` 启用生产配置，服务凭证不再使用本地默认值。
- `prod` 使用独立的正式数据库；直接复用含本地种子迁移记录的 `local` 数据库会导致 Flyway 校验失败。
- Nacos 使用 `NACOS_SERVER_ADDR` 和 `NACOS_DISCOVERY_IP`；业务数据库使用 `MYSQL_HOST`、`MYSQL_DATABASE`、`MYSQL_USER` 和 `MYSQL_PASSWORD`。
- 商品与订单服务配置 RabbitMQ；商品服务配置 `SEARCH_BACKEND=elasticsearch`、`ELASTICSEARCH_URI` 和全部 `STORAGE_*` 项，并通过 `docker compose --profile search up -d elasticsearch` 启动 ES。图片默认使用 `STORAGE_TYPE=local` 和 `STORAGE_LOCAL_DIR`，MinIO 模式再配置连接地址及凭据。
- 商品、用户和 Gateway 配置 `REDIS_HOST`、`REDIS_PASSWORD`；用户与 Gateway 配置 `JWT_SECRET`；四个业务服务配置 `INTERNAL_SERVICE_TOKEN`。
- `SERVER_ADDRESS`、`SERVER_PORT`、`FRONTEND_ORIGINS`、`SENTINEL_DASHBOARD`、`SENTINEL_CLIENT_IP`、`SENTINEL_TRANSPORT_PORT`、`PROMOTION_SELECTION_SEED` 和 `SW_AGENT_COLLECTOR_BACKEND_SERVICES` 按部署环境设置，生产日志为带 TraceId 的 JSON；生产 Sentinel 客户端默认启用，可用 `SENTINEL_ENABLED=false` 关闭。

## 集成测试资源

- 默认 `TEST_RESOURCE_MODE=shared`，复用 `docker compose up -d` 启动的开发基础设施，不再为每个测试类创建临时容器。
- 每个测试类生成带时间戳的唯一 `runId`，创建独立数据库、账号、Virtual Host、索引、配置组和 Redis key 前缀；Redis 默认使用 `15` 号库，禁止整库清空。
- 测试成功或失败都会清理当前 `runId` 的资源；异常中断留下的资源超过 24 小时后由后续测试清理，可通过 `TEST_STALE_RESOURCE_HOURS` 调整。
- 本地默认连接参数与 `compose.yaml` 一致。非默认环境可设置 `TEST_MYSQL_ADMIN_USER`、`TEST_MYSQL_ADMIN_PASSWORD`、`TEST_RABBITMQ_ADMIN_USER`、`TEST_RABBITMQ_ADMIN_PASSWORD`、`TEST_RABBITMQ_MANAGEMENT_URI`，以及 `TEST_REDIS_*`、`TEST_ELASTICSEARCH_URI`、`TEST_NACOS_*`。
- ES 未启用时跳过 4 个 ES 与 MQ 联动测试；需要运行时先启动共享 ES，再设置 `SEARCH_BACKEND=elasticsearch` 执行 `CatalogSearchIntegrationTest`。MySQL 搜索测试始终运行。
- 共享 MinIO 默认启动，两个实际上传测试仍需显式设置 `STORAGE_ENABLED=true` 后执行 `ObjectStorageIntegrationTest`；普通 Spring 测试关闭存储客户端，专项测试使用独立桶。
- 需要完全隔离的临时容器时，显式执行 `TEST_RESOURCE_MODE=testcontainers ./mvnw clean verify`，测试结束后同样自动清理。

## 验证命令

- 后端完整构建及测试：`./mvnw clean verify`。
- 单独运行 ES 搜索集成测试：`docker compose --profile search up -d elasticsearch && SEARCH_BACKEND=elasticsearch ./mvnw -pl catalog-service -am -Dtest=CatalogSearchIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`。
- 单独运行活动与缓存集成测试：`./mvnw -pl catalog-service -am -Dtest=PromotionIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`。
- 单独运行一个测试方法时，在 `-Dtest` 的类名后添加 `#方法名`。
- 默认集成测试需要先启动开发基础设施；Testcontainers 模式需要本机 Docker 正常运行，均不依赖 GitHub 云端 CI。
- 前端生产构建：`npm run build`。
- 前端 Playwright 测试：`npm run test:e2e`。
