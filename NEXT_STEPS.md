# 后续开发计划

## 当前状态

- `user-service`：统一管理后台用户、普通会员、登录鉴权和收货地址，端口 `8082`。
- `catalog-service`：统一管理商品、分类、品牌、SPU/SKU 和 Elasticsearch 搜索，端口 `8081`，商品变更继续通过 RabbitMQ 同步搜索索引。
- `order-service`：统一管理购物车、订单、模拟支付和超时取消，端口 `8087`；下单、订单明细写入和购物车清理使用同一个本地事务。
- `inventory-service`：独立负责库存预占、释放和支付后扣减，端口 `8083`。
- `catalog-api`、`user-api`、`inventory-api` 提供 Feign 调用契约，`smart-product-common` 提供通用技术能力，均为 JAR 模块。
- `common-test` 提供 Testcontainers `2.0.5` 测试基础，通过 `@IntegrationTest`、`RedisContainerSupport` 和 `MySqlContainerSupport` 统一容器生命周期，使用动态端口并按测试类复用临时容器。
- 数据库：会员与地址归入 `smart_product_system`，购物车与订单归入 `smart_product_order`；旧会员库和购物车库保留为迁移备份。
- 全新数据库：用户服务通过 `V2_1` 迁移确保只读角色存在，既有 `V3` 脚本保持不变；`V5` 本地种子幂等补齐库存查看授权，当前开发库的迁移校验已修复。
- 超时取消：RabbitMQ TTL + 死信队列触发取消，数据库定时扫描兜底，状态 CAS 和库存流水保证幂等。
- 搜索消费：ES 更新成功后才记录消费标记；使用商品更新时间作为 ES 外部版本号，旧更新和旧删除不会覆盖新数据。
- Outbox：通过 RabbitMQ publisher confirms/returns 等待 Broker 确认，Nack、路由返回或超时进入重试，不提前标记 `PUBLISHED`。
- Feign：配置连接/读取超时、一次有限重试和 Resilience4j 熔断，统一处理超时、服务不可用及熔断异常。
- 支付恢复：定时恢复超时处于 `PAYING` 的订单，使用稳定的恢复请求号幂等完成支付。
- 内部安全：`/api/internal/**` 统一校验服务凭证，API 模块通过 Feign 拦截器自动携带；本地服务与 Nacos 注册地址默认使用 `127.0.0.1`。
- 图片存储：商品和 SKU 图片通过 `catalog-service` 上传至 MinIO，支持 JPG、PNG、WebP，单张最大 5MB；使用真实图片校验、UUID 对象名和持久化数据卷。
- 自动化测试：后端 16 个单元测试和 15 个 Testcontainers 集成测试覆盖数据库迁移、真实读写、商品搜索同步、失败重试、订单库存、MQ 超时取消、数据库兜底和图片上传；前端 2 个 Playwright 测试覆盖商城搜索和登录路由拦截。
- 前端 API 路径和页面代码保持兼容，后台管理、商城、会员中心、购物车、结算、订单和支付页面均可用。
- 已验证商品及 SKU 图片上传、替换、商城显示、MinIO 重启后图片内容一致、ES 故障重试、旧事件覆盖、路由不可用时重试、支付中断恢复、Feign 熔断及半开恢复；临时测试数据已清理，现有会员及订单已保留。

## 后续开发顺序

1. 生产配置、日志监控和安全加固。
2. 按需补充订单发货、确认收货和售后等业务。

## 恢复开发

1. 在后端目录执行 `docker compose start` 启动基础设施。
2. 分别启动 `catalog-service`、`user-service`、`inventory-service`、`order-service` 和 `gateway` 的可执行 JAR。
3. 在前端目录执行 `npm run dev`。
4. 后台入口：`http://127.0.0.1:5173/admin/login`，商城入口：`http://127.0.0.1:5173/storefront`。
5. 会员注册入口：`http://127.0.0.1:5173/member/register`，购物车入口：`http://127.0.0.1:5173/cart`，订单入口：`http://127.0.0.1:5173/orders`。
6. 本地管理员：`admin / Admin@123456`，只读账号：`viewer / Viewer@123456`。
7. 订单支付时限默认 `PT15M`，可通过 `ORDER_PAYMENT_TIMEOUT` 调整，通过 `ORDER_EXPIRATION_SCAN_DELAY_MS` 调整数据库兜底扫描周期。
8. 支付恢复默认扫描 1 分钟未更新的 `PAYING` 订单，可通过 `ORDER_PAYMENT_RECOVERY_STALE_AFTER` 和 `ORDER_PAYMENT_RECOVERY_SCAN_DELAY_MS` 调整。
9. 内部服务凭证通过 `INTERNAL_SERVICE_TOKEN` 配置，监听地址通过 `SERVER_ADDRESS` 配置，Nacos 注册地址通过 `NACOS_DISCOVERY_IP` 配置。
10. MinIO API 地址为 `http://127.0.0.1:9000`，控制台为 `http://127.0.0.1:9002`，本地账号为 `minio_admin / Minio@123456`，图片桶为 `smart-product-images`。
11. 对象存储通过 `STORAGE_ENDPOINT`、`STORAGE_ACCESS_KEY`、`STORAGE_SECRET_KEY`、`STORAGE_BUCKET` 和 `STORAGE_PUBLIC_BASE_URL` 配置。

## 验证命令

- 后端完整构建及测试：`./mvnw clean verify`。
- 单独运行商品搜索集成测试：`./mvnw -pl catalog-service -am -Dtest=CatalogSearchIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`。
- 单独运行一个测试方法时，在 `-Dtest` 的类名后添加 `#方法名`。
- Testcontainers 测试需要本机 Docker 正常运行，使用独立临时容器并在结束后自动清理，不依赖 GitHub 云端 CI。
- 前端生产构建：`npm run build`。
- 前端 Playwright 测试：`npm run test:e2e`。
