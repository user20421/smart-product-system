# 后续开发计划

## 当前状态

- `user-service`：统一管理后台用户、普通会员、登录鉴权和收货地址，端口 `8082`。
- `catalog-service`：统一管理商品、分类、品牌、SPU/SKU 和 Elasticsearch 搜索，端口 `8081`，商品变更继续通过 RabbitMQ 同步搜索索引。
- `order-service`：统一管理购物车、订单、模拟支付和超时取消，端口 `8087`；下单、订单明细写入和购物车清理使用同一个本地事务。
- `inventory-service`：独立负责库存预占、释放和支付后扣减，端口 `8083`。
- `catalog-api`、`user-api`、`inventory-api` 提供 Feign 调用契约，`smart-product-common` 提供通用技术能力，均为 JAR 模块。
- 数据库：会员与地址归入 `smart_product_system`，购物车与订单归入 `smart_product_order`；旧会员库和购物车库保留为迁移备份。
- 超时取消：下单后向 RabbitMQ 延迟队列发送消息，到期通过死信队列消费并取消订单；数据库定时扫描继续兜底，状态 CAS 和库存流水保证幂等。
- 搜索消费：只有 Elasticsearch 更新成功后才记录消费标记，失败消息可以重试，已验证 ES 故障恢复场景。
- 支付恢复：定时扫描超时处于 `PAYING` 的订单，使用稳定的恢复请求号幂等完成支付，已验证库存扣减后支付中断的自动恢复。
- 内部安全：`/api/internal/**` 统一校验独立服务凭证，API 模块通过 Feign 拦截器自动携带；本地服务与 Nacos 注册地址默认使用 `127.0.0.1`。
- 订单支付时限默认 15 分钟，重复提交、重复支付、重复取消均不会重复变更库存。
- 前端 API 路径和页面代码保持兼容，后台管理、商城、会员中心、购物车、结算、订单和支付页面均可用。
- 已通过完整构建、真实浏览器业务回归、MQ 超时取消、ES 故障重试和支付自动恢复验证；临时测试数据已清理，现有会员及订单已保留。

## 后续开发顺序

1. 商品搜索事件增加版本或时间戳条件更新，避免乱序事件覆盖新数据。
2. 商品 Outbox 发布增加 RabbitMQ publisher confirms/returns，确认 Broker 接收后再标记发布完成。
3. 补充 OpenFeign 超时、有限重试和熔断配置，以及异常场景的自动化测试。
4. 商品图片文件上传、存储和访问。
5. 按需补充订单发货、确认收货和售后等业务。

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
