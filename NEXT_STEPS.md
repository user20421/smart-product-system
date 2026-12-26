# 后续开发计划

## 当前状态

- `user-service`：统一管理后台用户、普通会员、登录鉴权和收货地址，端口 `8082`。
- `catalog-service`：统一管理商品、分类、品牌、SPU/SKU 和 Elasticsearch 搜索，端口 `8081`，商品变更继续通过 RabbitMQ 同步搜索索引。
- `order-service`：统一管理购物车、订单、模拟支付和超时取消，端口 `8087`；下单、订单明细写入和购物车清理使用同一个本地事务。
- `inventory-service`：独立负责库存预占、释放和支付后扣减，端口 `8083`。
- `catalog-api`、`user-api`、`inventory-api` 提供 Feign 调用契约，`smart-product-common` 提供通用技术能力，均为 JAR 模块。
- 数据库：会员与地址归入 `smart_product_system`，购物车与订单归入 `smart_product_order`；旧会员库和购物车库保留为迁移备份。
- 超时取消：下单后向 RabbitMQ 延迟队列发送消息，到期通过死信队列消费并取消订单；数据库定时扫描继续兜底，状态 CAS 和库存流水保证幂等。
- 订单支付时限默认 15 分钟，重复提交、重复支付、重复取消均不会重复变更库存。
- 前端 API 路径和页面代码保持兼容，后台管理、商城、会员中心、购物车、结算、订单和支付页面均可用。
- 已通过四个业务服务的完整构建、真实 Chrome 下单支付回归和 RabbitMQ 超时取消验证；临时测试数据已清理，现有会员及订单已保留。

## 后续开发顺序

1. 商品图片文件上传、存储和访问。
2. 自动化测试、生产配置、日志监控和安全加固。
3. 按需补充订单发货、确认收货和售后等业务。

## 恢复开发

1. 在后端目录执行 `docker compose start` 启动基础设施。
2. 分别启动 `catalog-service`、`user-service`、`inventory-service`、`order-service` 和 `gateway` 的可执行 JAR。
3. 在前端目录执行 `npm run dev`。
4. 后台入口：`http://127.0.0.1:5173/admin/login`，商城入口：`http://127.0.0.1:5173/storefront`。
5. 会员注册入口：`http://127.0.0.1:5173/member/register`，购物车入口：`http://127.0.0.1:5173/cart`，订单入口：`http://127.0.0.1:5173/orders`。
6. 本地管理员：`admin / Admin@123456`，只读账号：`viewer / Viewer@123456`。
7. 订单支付时限默认 `PT15M`，可通过 `ORDER_PAYMENT_TIMEOUT` 调整，通过 `ORDER_EXPIRATION_SCAN_DELAY_MS` 调整数据库兜底扫描周期。
