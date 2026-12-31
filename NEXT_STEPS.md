# 后续开发计划

## 当前状态

- `user-service`：统一管理后台用户、普通会员、登录鉴权和收货地址，端口 `8082`。
- `catalog-service`：统一管理商品、分类、品牌和 SPU/SKU，端口 `8081`。搜索支持 MySQL 与 Elasticsearch 双模式，默认均为 `elasticsearch`，可显式设置 `SEARCH_BACKEND=mysql`；MySQL 模式的公开商品搜索、分类树和品牌列表优先读取从库，异常或延迟超过 5 秒回退主库；ES 模式通过 RabbitMQ 同步搜索索引，Outbox 默认每批 500 条。每 30 分钟统一选择 3 个 SPU，全部 SKU 打 7 折，活动接口为 `/api/open/promotions/current`。
- `order-service`：统一管理购物车、订单、模拟支付、超时取消、发货、确认收货和售后，端口 `8087`；下单、订单明细写入和购物车清理使用同一个本地事务。下单预占库存前通过独立事务写入恢复记录，失败或进程中断后自动核对并释放孤儿预占；审核通过但未完成的售后单由定时任务自动回补。系统自动生成智能物流与唯一运单号，会员可按商品和数量申请整单或部分退款，管理员按整份申请审批。
- `inventory-service`：独立负责库存预占、释放、支付后扣减和售后按量回补，端口 `8083`；库存流水与售后单号保证回补幂等，累计回补不超过原扣减数量。
- `catalog-api`、`user-api`、`inventory-api` 提供 Feign 调用契约，`smart-product-common` 提供通用技术能力，均为 JAR 模块。
- `common-test` 提供统一的集成测试资源生命周期：默认复用开发容器，每个测试类使用独立 MySQL 数据库及账号、Redis 前缀、RabbitMQ Virtual Host 及账号、Elasticsearch 索引、Nacos 配置组和 MinIO 桶；测试结束后自动清理，超过 24 小时的异常残留由后续测试清理。
- 数据库：会员与地址归入 `smart_product_system`，购物车与订单归入 `smart_product_order`；旧会员库和购物车库保留为迁移备份。
- 用户角色：仅保留一个固定管理员账号 `admin` 和多个普通会员，不开放新增管理员；`V6` 迁移删除 `viewer` 账号、角色及其权限关联，既有历史迁移脚本保持不变。
- 超时取消：RabbitMQ TTL + 死信队列触发取消，数据库定时扫描兜底，状态 CAS 和库存流水保证幂等。
- 履约售后：已支付订单由管理员一键发货，会员确认收货后申请售后；可退数量扣除已退和审核中数量，审批通过执行模拟退款并按量回补库存，审批拒绝不产生退款或库存变化；审核通过但回补失败的售后单由定时任务自动重试；重复申请、审核及退款保持幂等。
- 搜索消费：ES 更新成功后才记录消费标记；使用商品更新时间的微秒值作为 ES 外部版本号，同毫秒内的旧更新和旧删除也不会覆盖新数据。每次商品更新必须强制刷新 `updated_at`，避免上下架与删除事件共用版本导致删除后无法回写。正常启动只声明 RabbitMQ 拓扑并检查、更新索引，索引缺失或显式设置 `SEARCH_REBUILD_ON_STARTUP=true` 时才生成全量商品事件；手工全量补偿仍使用 `POST /api/admin/products/reindex`。单节点索引固定 1 个主分片、0 个副本。
- ES 故障专项已验证：停止 ES 时商品修改仍先提交 MySQL，搜索明确返回 `503`，失败事件保留到死信队列；ES 恢复并重新上架后，通过全量重建追平索引并清理已确认恢复的死信。
- Outbox：ES 模式通过 RabbitMQ publisher confirms/returns 等待 Broker 确认，Nack、路由返回或超时进入重试，不提前标记 `PUBLISHED`；消费者连续重试失败后进入 `product.search.dead-letter.queue`，避免异常消息被直接丢弃。管理员可调用 `POST /api/admin/products/reindex` 重新声明 RabbitMQ 拓扑并从 MySQL 生成全量商品事件，订单延迟消息发送失败也会重建拓扑并重试一次，仍失败则由数据库扫描取消。MySQL 模式直接查询最新商品数据，不生成搜索事件。已发布事件默认保留 7 天，清理任务通过 Redisson 互斥锁分批删除，每批 1000 条、每轮最多 50 批，`PENDING` 和 `RETRY` 永不清理。
- 限时抢购与缓存：同一时间窗口内所有用户看到相同商品，使用固定种子保证选品稳定；下单保存活动单价快照，售后按实付价退款。Redis 缓存当前活动，空结果短缓存防穿透、Redisson 自动续期锁防击穿、TTL 抖动与错峰重建防雪崩，商品变更在数据库事务提交后清理当前活动缓存与搜索计数缓存，避免提交前回填旧数据；普通商品不统一加缓存。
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

## 故障演练边界与验收

- **控制变量**：Redis、MQ、ES 专项均以 MySQL 持续正常为前提，分别模拟进程突然停止、网络中断、服务重启及数据全部丢失；MySQL 故障恢复作为独立阶段演练。
- **Redis**：覆盖登录、锁获取、持锁执行、缓存重建、AI 预览和消费标记。会话丢失允许重新登录，缓存必须可重建，锁丢失后的重复执行必须由数据库幂等保护，AI 预览丢失后不得直接执行写操作。
- **MQ**：覆盖消息发布、Broker 确认、消费处理、消费确认和 Broker 数据丢失。未确认消息必须重试，重复消息必须幂等，持久化无法找回的消息必须通过 Outbox、业务扫描或事件重放补偿。
- **ES**：覆盖查询、索引更新、消费和启动阶段故障。MySQL 商品数据为权威来源，恢复后通过重试和全量重建完成对账，旧事件不得覆盖新数据。
- **MySQL**：固定主从两台。主库严重故障时允许维护停机和返回 `503`，运维负责复制位点、备份与切换执行，开发负责业务对账与补偿，双方确认后再恢复访问。
- **统一验收**：不重复扣款、退款或扣库存，不超卖、不出现负库存，不丢失已接受业务；缓存、消息和 ES 可以暂时落后，但必须有记录、可重试、可补偿并最终追平。

每阶段执行真实故障测试和业务对账，随后运行相关回归测试、更新恢复记录并提交推送。简单进程重启、磁盘持久化恢复和空数据重建分别验证，不能用单一停止容器操作代替全部故障模型。

## 后续开发顺序

1. 后续按需评估普通商品缓存、更多性能优化和长时间连续运行的专项压测；新增缓存时继续同步设计穿透、击穿和雪崩防护。

## 恢复开发

1. 在后端目录执行 `docker compose up -d` 启动基础设施，默认启动 MySQL 主库与从库、Redis、RabbitMQ、Nacos 和 Elasticsearch，不启动 MinIO、SkyWalking 和 Sentinel；已有容器也可用 `docker compose start` 启动。新环境首次启动后执行 `python deploy/mysql/configure_replica.py`，初始化复制并启用从库只读保护；已有复制只负责启动和检查，不重置位点。Seata 已移除，当前业务不依赖 Seata。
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

- 日常优化统一使用只读接口 `GET /api/open/products/search/cursor?pageSize=10`，先以 10 个虚拟用户各请求 20 次热身，再以 **40 个虚拟用户各请求 50 次，共 2000 次请求/轮**。执行 `python deploy/load/load_test.py cursor --rounds 3` 可直接完成三轮并输出结果；优化前后保持接口、用户数和请求数一致，并记录吞吐量、平均响应、P95、错误率和本机负载。
- 2026-12-30 分档实测结果：20/1000 用户与请求数为 380.68 req/s、30/1500 为 419.77 req/s、50/2500 为 672.85 req/s、80/4000 为 622.51 req/s、100/5000 为 800.14 req/s、150/7500 为 807.41 req/s，各档错误率均为 0%。150 用户平均响应升至 175.04ms、P95 为 203.81ms，已出现吞吐平台与延迟增长。
- 50 用户连续三轮错误率均为 0%，吞吐量为 672.85、757.63、861.49 req/s，P95 为 98.72、75.41、77.14ms。后续 40 用户三轮对比错误率同样为 0%，吞吐量为 889.22、912.83、882.92 req/s，P95 降至 49.68、50.26、57.93ms，因此将 40 用户调整为日常基准。50 及更高档位仅用于探索瓶颈，错误率超过 1%、P95 超过 3000ms 或本机明显卡顿时停止升档。
- 2026-12-31 MySQL 主从只读路径实测三轮错误率均为 0%，吞吐量为 252.36、307.98、315.18 req/s，P95 为 211.38、145.34、142.37ms。该结果包含从库复制状态检查、从库页查询以及主库完整商品载荷加载，不与此前 ES 路径数据直接等价比较。
- 本轮工程与运维优化完成后，默认 ES 路径三轮错误率均为 0%，吞吐量为 570.96、888.39、983.63 req/s，P95 为 108.12、66.31、57.86ms。业务对账确认 12000 个开发商品、20000 笔开发订单及 52668 条库存流水均无孤儿记录、负库存或库存不匹配。

## 分页设计

- 商城使用 `GET /api/open/products/search`，会员订单使用 `GET /api/orders`，统一返回 `records`、`total`、`pageNum`、`pageSize`、`pages`。前端公共 `PaginationBar.vue` 提供总数、页码、上下页、每页条数和指定页跳转，筛选后回到第 1 页。
- `GET /api/open/products/search/cursor` 与 `GET /api/orders/cursor` 保留用于加载更多或长列表，返回 `records`、`nextCursor` 和 `hasMore`；ES 使用 `search_after`，游标绑定查询条件，以时间和 ID 稳定排序。
- 公开页码接口最多访问 10000 条结果，后台最多访问 100000 条，超出时返回 `PAGE_TOO_DEEP`，提示增加关键字、时间或状态筛选。
- 商品、订单、售后、库存现货和流水的 MySQL 页码查询使用延迟关联：先通过索引取当前页 ID，再回表读取当前页完整记录，避免深页读取大量宽行。库存现货不再一次返回全部数据。
- 商品库通过 `V12`、`V13` 增加排序及逻辑删除分页索引，订单库通过 `V6`、`V7` 增加同类索引。真实 `EXPLAIN` 已确认商品和订单深页子查询使用索引扫描，内层 `filesort` 已消除。
- MySQL 商城总数使用 5 秒 Redis 短缓存，商品或 SKU 变更通过版本号使旧缓存立即失效；Redis 故障时直接查询 MySQL。页码模式保留总数，游标模式不执行 `COUNT(*)`。

## Redis 与降级

- 本地 Redis 配置 `maxmemory=64mb`、`maxmemory-policy=noeviction`，容器上限 192MB；AOF 持久化保持开启。禁止淘汰会话和分布式锁；内存满时缓存写入失败并回源，登录等受保护操作明确失败。重点监控 `used_memory` 和拒绝写入错误，容量不足时评估升到 128MB；生产环境可将缓存与会话、锁拆分。
- AI 对话历史和指代上下文使用 30 分钟 TTL，待确认操作使用 Redis Hash 与 Lua CAS，确认、取消、过期、替换和退出登录均按状态流转；终态记录保留 1 小时。Redis 故障后需要重新生成确认预览，不直接执行写操作。
- 分类和品牌公共缓存使用 30 分钟加随机 TTL，后台修改在事务提交后失效；删除失败每 5 秒重试，商品服务启动时也会清理旧缓存，防止 Redis 恢复后长期读取失效内容。抢购缓存继续使用短 TTL、抖动和互斥锁，且只加载 3 个候选活动商品。
- Redis 故障时公共数据与抢购查询回源 MySQL。每个商品服务实例通过本地信号量限制每类回源最多 32 个并发、最多等待 200ms，可设置 `CATALOG_READ_MAX_CONCURRENT` 和 `CATALOG_READ_ACQUIRE_TIMEOUT_MS`；Sentinel 资源 `catalog:mysql:public`、`catalog:mysql:promotion` 继续提供分布式规则和限流，已验证阈值触发、HTTP 429、Nacos 动态规则和恢复。
- 认证保持失败关闭：Gateway 的会话存储异常返回 `503 AUTH_SERVICE_UNAVAILABLE`，其他未处理的数据访问异常返回 `503 DATA_ACCESS_UNAVAILABLE`，不会仅凭 JWT 绕过会话校验。Redis 故障期间登录、退出及受保护业务可能不可用，未撤销会话保留到原 TTL。
- `PromotionCacheRedisFailureIntegrationTest` 使用独立 Redis 容器实际停止并重启服务，验证锁丢失后另一客户端可获得同一把锁，同时原缓存加载仍正确返回，恢复后的缓存也可正常命中。Redisson 续期失败不会自动中断业务方法，订单状态、支付幂等、库存约束、Outbox 与 ES 外部版本继续保证最终结果。
- Redis 故障专项同时验证：会话丢失返回 `401` 并由前端引导重新登录，Redis 连接异常返回 `503`；消费标记写失败会重试索引操作，解锁失败不会撤销已完成的支付恢复或 Outbox 发布，AI 操作预览丢失后不会执行加购。相关 37 项专项与业务回归测试已通过。

## RabbitMQ 故障恢复

- 商品搜索交换机和主队列、死信交换机与死信队列均为 durable，业务消息使用持久化投递。新环境由商品服务启动初始化自动声明。
- 已有旧版 `product.search.queue` 没有死信参数，不能直接重新声明。先确认消息已经消费或补偿，再执行 `bash deploy/rabbitmq/configure-product-search.sh`；脚本只删除消息数为 0 的旧队列并设置兼容策略，有消息时会拒绝操作。随后重启商品服务或调用重建接口。
- Broker 暂时不可用时，商品 Outbox 保持 `PENDING` 或 `RETRY`，恢复后自动发布。管理员也可调用 `POST /api/admin/products/reindex`，重新声明队列与交换机并从 MySQL 全量重建商品事件；该路由单独设置 `response-timeout: 300000`（300 秒，毫秒值），避免普通查询的 10 秒限制中断补偿。
- 队列、交换机或 Broker 数据全部丢失时，先恢复 RabbitMQ，再调用重建接口；订单超时取消和支付恢复由数据库扫描兜底，不能仅依赖 Broker 中是否还保留消息。
- 死信队列中的消息需要结合事件 ID、商品 ID 和 Outbox 记录排查。排除 ES、Redis 或数据格式问题后，通过全量重建生成新事件，不能无检查地反复投递同一毒消息。
- 已实测 Broker 停止时 Outbox 进入 `RETRY`、恢复后自动发布；删除商品和订单队列及交换机后均可重建。全量重建通过 Gateway 成功生成 12030 个商品事件，`response-timeout: 300000` 生效，订单测试数据已取消并释放库存。本轮正常启动约 9 秒且未新增全量事件；手工全量重建接口约 16.19 秒生成 12030 个事件，队列全部消费确认后 ES 上架商品为 10826 个，本次验证产生的已发布事件已清理。

## MySQL 主从、备份与人工切换

- 主库 `localhost:3306` 负责所有写入及订单、库存、支付、售后等强一致查询；从库 `localhost:3307` 只承担 MySQL 模式下的商品搜索、分类树和品牌列表。商品完整详情及 SKU 数据仍从主库加载。
- 只读连接池使用 `readonly_app`，只允许查询商品库及查看复制状态。每次从库查询前检查 `Replica_IO_Running`、`Replica_SQL_Running` 和 MySQL 8.4 的 `Seconds_Behind_Source`；任一线程异常、延迟大于 `MYSQL_REPLICA_MAX_LAG_SECONDS`（默认 5 秒）或查询失败时回退主库。可设置 `MYSQL_REPLICA_ENABLED=false` 完全关闭从库尝试并直接使用主库。
- 从库启用 `read_only` 和 `super_read_only`，防止误写；Hikari 只读连接池初始化失败不阻止商品服务启动，容器编排也不强制等待从库健康。
- 主库写入通过 ROW 格式 binlog 同步到从库，两台实例均通过 `binlog_expire_logs_seconds=604800` 自动保留 7 天。两个实例显式固定 relay log 前缀，避免容器重建后主机名变化导致旧复制元数据找不到文件。该机制提供读扩展、备份和人工恢复基础，不替代数据库事务、幂等、唯一约束及定期对账。

### 复制检查与故障演练

```bash
docker exec smart-product-mysql-replica mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "SHOW REPLICA STATUS\G"
docker compose stop mysql-replica
curl -fsS "http://127.0.0.1:8080/api/open/products/search?keyword=%E5%8D%8E%E4%B8%BA&pageNum=1&pageSize=3"
curl -fsS "http://127.0.0.1:8080/api/open/categories/tree"
curl -fsS "http://127.0.0.1:8080/api/open/brands"
docker compose up -d mysql-replica
```

执行前设置本机 `MYSQL_ROOT_PASSWORD`。停止从库后三个接口应继续返回成功；恢复后再次检查复制状态，要求两个线程均为 `Yes`、`Last_IO_Error` 和 `Last_SQL_Error` 为空，并确认延迟恢复到可接受范围。日志出现 `fallback to primary` 表示已回退，出现 `replica recovered` 表示已恢复从库查询。

### 备份与恢复验证

在 Git Bash 中执行，备份目录已被 Git 忽略：

```bash
mkdir -p deploy/mysql/replica-init
docker exec smart-product-mysql sh -c 'mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --source-data=2 --set-gtid-purged=OFF --routines --events --triggers --databases smart_product_catalog smart_product_system smart_product_inventory smart_product_order' > deploy/mysql/replica-init/backup.sql
```

备份保留导出时的 binlog 文件和位点，供新从库接续复制。恢复只能导入新建的空实例，不能在现有业务主库上执行：

```bash
docker exec -i <空MySQL容器名> mysql -uroot -p"<root密码>" < deploy/mysql/replica-init/backup.sql
docker exec <空MySQL容器名> mysql -uroot -p"<root密码>" -e "SELECT COUNT(*) FROM smart_product_catalog.product_spu; SELECT COUNT(*) FROM smart_product_order.order_info;"
```

核对表数量、关键业务记录和备份日志。转储包含四个业务库，不包含 MySQL 系统库中的账号和权限，恢复后需要另行核对或重建业务账号、复制账号及权限。

### 主库故障的人工切换

1. 记录故障时间、主从 binlog 文件与位点、复制错误和业务日志。先执行 `python deploy/nacos/set_maintenance.py enable`，Gateway 会对业务请求返回 `503 SYSTEM_MAINTENANCE`，健康检查仍保持可用。再停止 `ai-service`、`order-service`、`inventory-service`、`catalog-service` 和 `user-service` 的写入入口，本地进程则逐个停止。
2. 在主库仍可访问时执行 `SHOW BINARY LOG STATUS`，与从库 `SHOW REPLICA STATUS` 的 `Relay_Source_Log_File`、`Exec_Source_Log_Pos` 对照。只有确认从库已应用全部已提交数据后才能提升；无法追平时先评估缺失 binlog，不能强行当作无数据丢失。
3. 在待提升的从库执行以下命令，并保留输出：

```bash
docker exec smart-product-mysql-replica mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "STOP REPLICA; SET GLOBAL super_read_only=OFF; SET GLOBAL read_only=OFF;"
```

4. 将六个应用的 `MYSQL_HOST`、`MYSQL_PORT` 指向新主库，核验业务账号权限后重启。此时不要让旧主库继续接收写入，避免双主误写。
5. 原主库修复后清空其不一致数据，以新主库备份重新建立从库，不能直接启动旧复制链路。新从库使用备份中的位点执行 `CHANGE REPLICATION SOURCE TO`，并保留 `GET_SOURCE_PUBLIC_KEY=1` 以支持本地 `caching_sha2_password` 认证。
6. 将商品服务的 `MYSQL_REPLICA_HOST` 指向新从库，恢复应用，复核搜索、下单、支付、取消、退款和库存对账。没有可用新从库前设置 `MYSQL_REPLICA_ENABLED=false`，由新主库承担全部查询；新从库就绪后再开启。
7. 业务验证通过后执行 `python deploy/nacos/set_maintenance.py disable` 恢复访问，并再次检查所有服务健康。自动主库选举和切换暂未引入；人工切换必须保留位点、命令输出和应用日志，以便定位并修复一致性问题。

本次演练已生成 227100402 字节备份，核对主从位点后提升从库，在新主库上完成下单、取消和库存释放，再切回原主库及原主从关系。两个方向的复制均追平，四个业务库的数据计数一致，维护模式开启和关闭均通过真实请求验证。

### Redisson 锁边界

- 使用官方 `redisson-spring-boot-starter 4.9.0`，匹配 Spring Boot 3.5 的 `redisson-spring-data-35`，复用各服务现有 `spring.data.redis` 配置。
- 抢购缓存重建使用 `tryLock(2, TimeUnit.SECONDS)`，不指定固定租期，由 Redisson watchdog 自动续期；获锁后再次读取缓存，避免等待线程重复重建，最终仅由持锁线程解锁。Redis 故障时按原降级策略回源 MySQL。
- 商品 Outbox、订单超时取消和支付恢复使用 `tryLock(0, TimeUnit.SECONDS)` 实现多实例互斥；拿不到锁或锁服务异常时跳过本轮，下个调度周期重试。
- 分布式锁只减少重复执行，订单状态 CAS、库存行锁与条件更新、消息幂等和数据库事务仍是正确性的最终保障。

## 健康告警、备份与故障演练

- `python deploy/ops/health_check.py` 检查六个基础容器、Redis 内存与淘汰策略、复制线程和延迟、Outbox 积压与保留清理、订单库存及售后恢复、RabbitMQ 队列、ES 和 Nacos；添加 `--apps` 后同时要求六个业务服务健康。全容器部署时设置 `OPS_APP_CHECK_MODE=container`，直接读取各容器健康状态，不要求后端端口映射到宿主机。
- 健康检查退出码为 `0`（无告警）、`1`（有警告）、`2`（有失败）。阈值通过 `OPS_REDIS_MEMORY_WARN_RATIO`、`OPS_REPLICA_LAG_WARN_SECONDS`、`OPS_OUTBOX_WARN`、`OPS_OUTBOX_AGE_WARN_SECONDS` 和 `OPS_RABBITMQ_BACKLOG_WARN` 调整，可将标准输出和退出码接入现有定时告警。
- `python deploy/mysql/backup.py create` 使用一致性快照导出四个业务库并直接压缩为 `.sql.gz`，默认保留最近 7 份，只有新备份成功后才轮换旧文件。备份目录 `deploy/mysql/backups` 已忽略，不提交 Git；`BACKUP_RETENTION_COUNT` 可调整保留数量。
- `python deploy/mysql/backup.py create --verify` 额外创建无宿主机端口、无持久卷的临时空 MySQL，导入最新备份并逐表比对四个业务库的记录数，结束后自动删除临时容器。`python deploy/mysql/backup.py verify` 验证最新备份，`--file` 可指定历史文件。恢复对账应在无业务写入的维护窗口执行，避免备份后的正常写入造成计数差异。
- 可每日执行 `create`，每周在维护窗口执行 `create --verify`。备份不包含 MySQL 系统库账号，正式恢复时还需按部署环境重建业务和复制账号。
- `python deploy/storage/backup.py create --verify` 备份本地商品图片目录并逐文件校验 SHA256，默认保留最近 7 份；`python deploy/storage/backup.py verify` 验证最新图片备份。图片目录通过 `STORAGE_LOCAL_DIR` 指定，备份目录通过 `STORAGE_BACKUP_DIR` 指定，`STORAGE_BACKUP_RETENTION_COUNT` 调整保留数量。备份与恢复验证文件均不提交 Git。
- `python deploy/ops/fault_drill.py redis|rabbitmq|elasticsearch` 只展示演练计划；添加 `--execute` 才停止目标容器。脚本先检查 MySQL、六个应用和数据基线，RabbitMQ 有未处理消息时拒绝演练，随后开启维护模式、停止并恢复目标、核对业务数据。恢复成功才关闭维护模式，失败时保持维护状态供人工处理。
- 最终验证备份为 402542 字节，SHA256 为 `6b81b2eb2afd7d9fb9ae187b7e714ac09bf2514b261ee074762749cfbd9499b2`；空实例恢复后四个业务库 28 张表的记录数全部一致。Redis、RabbitMQ、Elasticsearch 停止恢复前后六个服务健康和业务数据一致。

```bash
python deploy/ops/health_check.py --apps
python deploy/mysql/backup.py create --verify
python deploy/mysql/backup.py verify
python deploy/ops/fault_drill.py redis --execute
```

## 配置边界与 Nacos 发布

- Nacos Server 与客户端统一使用 `3.0.3`，修复了 3.x 客户端的 `public` 与 2.x 服务端空命名空间不一致造成的每 200ms 重复配置推送。控制台地址为 `http://127.0.0.1:18080`，健康端点为 `/v3/console/health/readiness`。升级前备份位于 `deploy/nacos/backups`，不提交 Git。两次主动配置变更各触发一次监听后，连续观察 1800 秒没有额外 `data-received`，期间完成了真实业务、备份和三类中间件停止恢复验证。
- 本地 Nacos 仅绑定回环地址，客户端和控制台鉴权关闭，控制台兼容接口仅用于现有测试资源清理。容器必须配置 Base64 签名密钥和节点身份；本地默认值位于 Compose，部署环境通过 `NACOS_AUTH_TOKEN`、`NACOS_AUTH_IDENTITY_KEY` 和 `NACOS_AUTH_IDENTITY_VALUE` 替换。
- 各模块的 `application.yml` 只保留稳定框架配置、本地安全默认值和环境变量占位；`application-local.yml` 管理本地非敏感差异，Nacos 地址、端口和命名空间由本地启动环境提供。
- 数据库、Redis、RabbitMQ、JWT、内部服务凭证和模型 API Key 均通过环境变量注入，不写入 Nacos 模板或提交新的明文凭据。本地已有默认值仅供开发使用。
- `deploy/nacos/config/local` 与 `deploy/nacos/config/prod` 保存非敏感运维配置，包括搜索后端、订单恢复参数、AI 模型参数、会话时长和 Gateway 超时。两个环境必须使用不同的 Nacos 命名空间，`prod` 发布时必须显式设置 `NACOS_NAMESPACE`。
- `local` 使用 `optional:nacos`，允许离线启动；`prod` 开启 `spring.cloud.nacos.config.fail-fast=true`，配置中心不可用时阻止服务带错误配置启动。
- Sentinel 规则位于 `deploy/sentinel/rules`，发布到 `SENTINEL_GROUP` 并支持动态下发。搜索后端、定时任务表达式、条件 Bean 和模型客户端等配置修改后需要重启对应服务，不能当作实时开关使用。
- 每项配置只保留一个主要来源；修改前先确认它属于启动配置、Nacos 运维配置还是环境凭据，并记录是否需要重启。
- 维护模式由 Gateway 的 `maintenance.enabled` 控制，可用 `MAINTENANCE_ENABLED` 设置启动默认值，或通过 `python deploy/nacos/set_maintenance.py enable|disable` 动态切换。`catalog-reindex` 路由的超时属于启动配置，修改后需要重启 Gateway。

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

## 生产部署验收

`compose.prod.yaml` 只覆盖生产差异，`compose.yaml` 和 `compose.deploy.yaml` 的本地开发默认值保持不变。生产覆盖启用 `prod` Profile、Nacos 客户端与控制台鉴权，并要求显式提供所有密码和密钥。现有运维脚本使用的控制台兼容接口保留，但由鉴权保护。

1. 将 `.env.example` 复制为 `.env`，替换所有 `change_me`、数据库账号、JWT、内部服务凭证和 Nacos 签名密钥。`NACOS_AUTH_TOKEN` 必须是解码后不少于 32 字节的 Base64 字符串，可使用 `python -c "import secrets,base64;print(base64.b64encode(secrets.token_bytes(48)).decode())"` 生成。命名空间、前端域名及密码不要复用开发示例。`LOCAL_STORAGE_DIR` 是图片宿主机目录，默认 `/var/lib/smart-product/storage`；`STORAGE_LOCAL_DIR` 是容器内固定路径 `/app/storage`。
2. 先启动基础设施：

```bash
docker compose -f compose.yaml -f compose.prod.yaml up -d mysql mysql-replica redis rabbitmq elasticsearch nacos
```

3. 建立复制、初始化 Nacos 管理员并发布生产配置：

```bash
python deploy/mysql/configure_replica.py
python deploy/nacos/bootstrap_auth.py
NACOS_NAMESPACE=prod python deploy/nacos/publish.py --profile prod
```

`bootstrap_auth.py` 先尝试登录，需要时才初始化管理员，可重复执行。`NACOS_NAMESPACE` 必须与 `.env` 中的值一致。数据库初始化脚本使用 `deploy/mysql/init/02-create-app-users.sh` 中的环境变量创建业务、只读和复制账号，仅在新数据卷首次初始化时自动执行；已有数据卷的凭据变更应通过正常账号轮换流程处理，不能靠删除数据卷实现。
4. 创建图片目录并授权给容器使用的 UID/GID `10001`，再构建并启动全部应用。自定义 `LOCAL_STORAGE_DIR` 时替换第一条命令的路径：

```bash
sudo install -d -o 10001 -g 10001 -m 750 /var/lib/smart-product/storage
docker compose -f compose.yaml -f compose.deploy.yaml -f compose.prod.yaml up -d --build
```

5. 使用 `OPS_APP_CHECK_MODE=container python deploy/ops/health_check.py --apps` 检查基础设施和六个业务服务，再执行浏览器测试、`python deploy/load/load_test.py cursor --rounds 3` 及 `python deploy/mysql/backup.py create --verify`。图片备份使用宿主机目录，例如 `STORAGE_LOCAL_DIR=/var/lib/smart-product/storage python deploy/storage/backup.py create --verify`；自定义目录时同步替换。本地干净环境验收前，先停止六个开发 JAR 和本项目旧基础容器，可用 `-p smart-product-prod-validation` 隔离新数据卷，原数据卷保留。

仅在空库验收时，可执行 `python deploy/ops/seed_validation_data.py` 准备分类、品牌、仓库和管理员，再用 `deploy/dev-data/rebuild.py` 生成验收商品与订单；正式部署不要执行这些测试数据脚本。已实测生产 Profile、Nacos 鉴权、数据库初始化、主从复制、全部容器启动、索引重建、25 项浏览器测试、三轮压测和空实例备份恢复。

## 生产配置

- 通过 `SPRING_PROFILES_ACTIVE=prod` 启用生产配置，服务凭证不再使用本地默认值。
- `prod` 使用独立的正式数据库；直接复用含本地种子迁移记录的 `local` 数据库会导致 Flyway 校验失败。
- Nacos 使用 `NACOS_SERVER_ADDR` 和 `NACOS_DISCOVERY_IP`；业务数据库使用 `MYSQL_HOST`、`MYSQL_DATABASE`、`MYSQL_USER` 和 `MYSQL_PASSWORD`。
- 商品与订单服务配置 RabbitMQ；商品服务配置 `SEARCH_BACKEND=elasticsearch`、`ELASTICSEARCH_URI` 和全部 `STORAGE_*` 项，并通过 `docker compose --profile search up -d elasticsearch` 启动 ES。图片默认使用 `STORAGE_TYPE=local`，容器部署通过 `LOCAL_STORAGE_DIR` 指定宿主机目录，`STORAGE_LOCAL_DIR` 保持容器内的 `/app/storage`，MinIO 模式再配置连接地址及凭据。
- 商品、订单、用户和 Gateway 配置 `REDIS_HOST`、`REDIS_PASSWORD`；用户与 Gateway 配置 `JWT_SECRET`；四个业务服务配置 `INTERNAL_SERVICE_TOKEN`。
- `SERVER_ADDRESS`、`SERVER_PORT`、`FRONTEND_ORIGINS`、`SENTINEL_DASHBOARD`、`SENTINEL_CLIENT_IP`、`SENTINEL_TRANSPORT_PORT`、`PROMOTION_SELECTION_SEED` 和 `SW_AGENT_COLLECTOR_BACKEND_SERVICES` 按部署环境设置，生产日志为带 TraceId 的 JSON；生产 Sentinel 客户端默认启用，可用 `SENTINEL_ENABLED=false` 关闭。

## 集成测试资源

- 默认 `TEST_RESOURCE_MODE=shared`，复用 `docker compose up -d` 启动的开发基础设施，不再为每个测试类创建临时容器。
- 每个测试类生成带时间戳的唯一 `runId`，创建独立数据库、账号、Virtual Host、索引、配置组和 Redis key 前缀；Redis 默认使用 `15` 号库，禁止整库清空。
- 测试成功或失败都会清理当前 `runId` 的资源；异常中断留下的资源超过 24 小时后由后续测试清理，可通过 `TEST_STALE_RESOURCE_HOURS` 调整。
- 本地默认连接参数与 `compose.yaml` 一致。非默认环境可设置 `TEST_MYSQL_ADMIN_USER`、`TEST_MYSQL_ADMIN_PASSWORD`、`TEST_RABBITMQ_ADMIN_USER`、`TEST_RABBITMQ_ADMIN_PASSWORD`、`TEST_RABBITMQ_MANAGEMENT_URI`，以及 `TEST_REDIS_*`、`TEST_ELASTICSEARCH_URI`、`TEST_NACOS_*`。
- ES 未启用时跳过 4 个 ES 与 MQ 联动测试；需要运行时先启动共享 ES，再设置 `SEARCH_BACKEND=elasticsearch` 执行 `CatalogSearchIntegrationTest`。MySQL 搜索测试始终运行。
- 共享 MinIO 默认启动，两个实际上传测试仍需显式设置 `STORAGE_ENABLED=true` 后执行 `ObjectStorageIntegrationTest`；普通 Spring 测试关闭存储客户端，专项测试使用独立桶。
- 隔离测试的 Nacos 与主环境统一为 `3.0.3`，使用新版控制台健康端点；隔离 Redis 启用独立测试密码，避免 Redisson 对空密码发送 `AUTH`。需要完全隔离的临时容器时，显式执行 `TEST_RESOURCE_MODE=testcontainers ./mvnw clean verify`，测试结束后同样自动清理。

## 验证命令

- 后端完整构建及测试：`./mvnw clean verify`。
- 单独运行 ES 搜索集成测试：`docker compose --profile search up -d elasticsearch && SEARCH_BACKEND=elasticsearch ./mvnw -pl catalog-service -am -Dtest=CatalogSearchIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`。
- 单独运行活动与缓存集成测试：`./mvnw -pl catalog-service -am -Dtest=PromotionIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`。
- 单独运行一个测试方法时，在 `-Dtest` 的类名后添加 `#方法名`。
- 默认集成测试需要先启动开发基础设施；Testcontainers 模式需要本机 Docker 正常运行，均不依赖 GitHub 云端 CI。
- 前端生产构建：`npm run build`。
- 前端 Playwright 测试：`npm run test:e2e`。
