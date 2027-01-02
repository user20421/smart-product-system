# order-service

[返回项目总览](../README.md)

订单中心负责购物车、下单、模拟支付、超时取消、发货、确认收货、售后退款及交易恢复任务。

- 默认地址：`127.0.0.1:8087`
- 数据库：`smart_product_order`
- 依赖：MySQL、Redis/Redisson、RabbitMQ、Nacos
- 启动类：`com.smart.order.OrderServiceApplication`

## 服务调用

- [catalog-api](../catalog-api/README.md)：查询 SKU、商品价格与活动快照。
- [user-api](../user-api/README.md)：查询并校验会员收货地址。
- [inventory-api](../inventory-api/README.md)：预占、释放、扣减和回补库存。

Feign 默认连接超时 2 秒、读取超时 5 秒；Sentinel 提供熔断保护。远程故障不会改变已提交订单的状态，补偿任务根据 MySQL 记录继续处理。

## 接口分组

| 接口前缀 | 用途 |
| --- | --- |
| `/api/cart/**` | 会员购物车查询、添加、修改和删除 |
| `/api/orders/**` | 下单、页码/游标查询、支付、取消、确认收货和售后申请 |
| `/api/admin/orders/**` | 后台订单查询和发货 |
| `/api/admin/after-sales/**` | 售后查询、审批通过和拒绝 |
| `/api/internal/orders/**` | AI 查询会员近期订单 |
| `/api/internal/cart/members/**` | AI 购物车查询与确认后加购 |
| `/api/internal/orders/assistant/**` | 智能售后资料、配置、执行、复核和审计，仅限内部服务凭证 |

## 数据所有权

Flyway 迁移位于 `src/main/resources/db/migration`，核心表包括：

- `cart_item`
- `order_info`、`order_item`
- `payment_record`
- `after_sale`、`after_sale_item`、`refund_record`
- `order_inventory_recovery`

订单创建、订单明细写入、库存恢复记录和购物车清理按业务边界使用本地事务。会员请求号、订单号、支付号、售后号和退款号等唯一约束提供幂等保护。

## 交易与恢复

- **下单**：保存商品、单价、活动和地址快照，先持久化库存恢复记录，再预占库存。
- **支付**：模拟支付通过状态 CAS 和请求号保证幂等；超时处于 `PAYING` 的订单由恢复任务继续处理。
- **超时取消**：RabbitMQ TTL 与死信队列触发取消，数据库扫描兜底；发布确认或路由失败会重试。
- **库存恢复**：下单失败或进程中断后扫描恢复记录，核对订单状态并释放孤儿预占。
- **履约**：管理员发货后生成模拟物流和唯一运单号，会员确认收货。
- **售后**：支持整单或部分申请，审核通过后模拟退款并按量回补；审核拒绝不产生退款或库存变化。
- **售后恢复**：审核通过但回补未完成的单据由定时任务重试。
- **记录清理**：已完成的库存恢复记录默认保留 30 天并分批删除，未完成记录不清理。

分布式锁仅用于多实例任务互斥，订单状态、支付幂等、库存约束和数据库事务才是正确性的最终保障。

## 智能售后助手

`assistant` 包聚合订单、支付、售后明细、历史申请和助手配置，为 Python 智能体提供真实审核资料。`AfterSalePolicyService` 独立校验订单状态、支付、退款金额、申请数量、重复待审、售后期限和自动通过金额上限，模型不能覆盖这些硬性结论。

- 配置保存于 `after_sale_assistant_setting`，支持 `PREVIEW`（后台自动预审）、`SINGLE_AUTO`（单笔自动审核）、`ALL_AUTO`（全部自动审核）和 `DISABLED`；默认停用，自动通过上限 100 元、售后期限 7 天。
- 内部待审接口按最早申请顺序和当前模式返回有限批量，通过自动审核审计排除已处理申请；全量模式可复用有效预审结果，避免重复调用模型。
- `AfterSaleService.approveReviewed` 和 `rejectReviewed` 复用传统审批、退款与库存回补逻辑，执行前校验审核 ID 和预期版本。
- 自动执行还会复核当前模式及 Java 策略；已处理或状态变化的申请不会重复执行。
- `after_sale_review_audit` 追加保存每次审核状态、决定、总结和执行消息，不提供更新或删除业务接口。
- 执行异常通过结果接口只读对账，已审核通过但未完成回补的单据继续由现有售后恢复任务处理。

## 主要配置

- 数据库与中间件：`MYSQL_*`、`REDIS_*`、`RABBITMQ_*`
- 支付超时：`ORDER_PAYMENT_TIMEOUT`
- 支付恢复：`ORDER_PAYMENT_RECOVERY_*`
- 超时取消：`ORDER_EXPIRATION_*`
- 库存恢复：`ORDER_INVENTORY_RECOVERY_*`
- 售后恢复：`ORDER_AFTER_SALE_RECOVERY_*`
- Sentinel：`SENTINEL_*`
- 内部安全：`INTERNAL_SERVICE_TOKEN`

默认值见 [application.yml](src/main/resources/application.yml)，恢复周期等非敏感值可由 Nacos 下发。条件 Bean 和调度配置修改后需要重启服务。

## 构建与测试

```powershell
./mvnw.cmd -pl order-service -am -DskipTests package
./mvnw.cmd -pl order-service -am test
java -jar order-service/target/order-service-0.0.1-SNAPSHOT.jar
```

测试覆盖订单完整流程、支付与超时恢复、库存补偿、售后退款、消息发布确认、Feign 熔断、AI 加购和数据库分页。
