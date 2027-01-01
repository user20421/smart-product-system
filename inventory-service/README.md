# inventory-service

[返回项目总览](../README.md)

库存中心独立负责仓库、SKU 库存、库存流水，以及下单预占、取消释放、支付扣减和售后回补。

- 默认地址：`127.0.0.1:8083`
- 数据库：`smart_product_inventory`
- 依赖：MySQL、Nacos
- 启动类：`com.smart.inventory.InventoryServiceApplication`

该服务不依赖 Redis 或 RabbitMQ 完成库存扣减，库存正确性由 MySQL 事务、行锁、条件更新和唯一约束保证。

## 接口分组

| 接口前缀 | 用途 |
| --- | --- |
| `/api/admin/warehouses` | 仓库列表 |
| `/api/admin/inventory/stocks` | 现货分页查询 |
| `/api/admin/inventory/flows` | 库存流水分页查询 |
| `/api/admin/inventory/stocks/inbound`、`/outbound` | 管理员入库和出库调整 |
| `/api/internal/inventory/availability` | 批量查询 SKU 可用量 |
| `/api/internal/inventory/reservations` | 创建预占、释放预占和支付扣减 |
| `/api/internal/inventory/restocks` | 售后按量回补 |

内部接口由 `X-Internal-Token` 校验，调用方使用 [inventory-api](../inventory-api/README.md)。

## 数据所有权

Flyway 迁移位于 `src/main/resources/db/migration`，核心表包括：

- `warehouse`：仓库主数据。
- `inventory_stock`：仓库与 SKU 的现货、预占和扣减数量。
- `inventory_flow`：每次库存变动的审计流水和幂等请求号。

库存数量与流水在同一本地事务中更新。`request_no` 等唯一约束防止重复预占、扣减、释放、回补或人工调整。

## 业务约束

- 预占只能占用可用库存，条件更新防止并发超卖和负库存。
- 支付扣减基于已有预占，重复支付不会重复扣减。
- 取消只释放尚未扣减的预占，重复释放保持幂等。
- 售后按商品和数量回补，累计回补不超过原扣减数量。
- 后台现货与流水使用分页和延迟关联，避免一次加载全部库存记录。

## 运营巡检接口

`GET /api/internal/inventory/inspection/risks?days=7&limit=5` 返回库存巡检结果，仅限内部服务凭证调用。

- `availableQty` 直接作为可用库存，不重复扣除 `lockedQty`。
- 近 7 天消耗使用 `DEDUCT` 与 `OUTBOUND` 的 `ABS(change_qty)` 聚合。
- 只返回有实际消耗且可售天数小于 5 的记录，最多 5 条。
- 建议补货量按补足 10 天库存计算，窗口支持 1～30 天。
- 查询走主库，避免从库延迟影响经营判断。

## 主要配置

- `MYSQL_HOST`、`MYSQL_DATABASE`、`MYSQL_USER`、`MYSQL_PASSWORD`
- `NACOS_SERVER_ADDR`、`NACOS_NAMESPACE`、`NACOS_USERNAME`、`NACOS_PASSWORD`
- `INTERNAL_SERVICE_TOKEN`，对应配置键 `security.internal.token`
- `SERVER_ADDRESS`、`SERVER_PORT`

默认值见 [application.yml](src/main/resources/application.yml)。

## 构建与测试

```powershell
./mvnw.cmd -pl inventory-service -am -DskipTests package
./mvnw.cmd -pl inventory-service -am test
java -jar inventory-service/target/inventory-service-0.0.1-SNAPSHOT.jar
```

测试覆盖数据库迁移、库存预占、扣减、释放、回补、并发和幂等。订单进程中断后的孤儿预占由 `order-service` 恢复任务调用本服务完成补偿。
