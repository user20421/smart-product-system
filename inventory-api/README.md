# inventory-api

[返回项目总览](../README.md)

库存服务的 Feign 契约与请求、响应 DTO 模块，打包为 JAR，不独立运行。

## 契约

`InventoryClient` 对应 `/api/internal/inventory`：

| 方法 | HTTP 接口 | 用途 |
| --- | --- | --- |
| `reserve` | `POST /reservations` | 按订单预占库存 |
| `release` | `DELETE /reservations/{orderNo}` | 释放未扣减预占 |
| `deduct` | `POST /reservations/{orderNo}/deduction` | 支付后扣减已预占库存 |
| `restock` | `POST /restocks` | 售后按商品和数量回补 |
| `getAvailability` | `POST /availability` | 批量查询 SKU 可用量 |

## 使用方

- `order-service`：下单、取消、支付、售后和恢复任务。
- `catalog-service`：展示商品可用库存。

`InventoryApiConfiguration` 自动携带内部服务凭证和调用方名称。接口实现位于 [inventory-service](../inventory-service/README.md)。

## 维护约束

- 库存操作必须以订单号、请求号等稳定业务标识保持幂等。
- 修改请求字段或状态语义时，需要同时验证正常交易与恢复任务。
- 不能用远程调用重试替代数据库唯一约束和库存流水。

## 构建与验证

```powershell
./mvnw.cmd -pl inventory-api -am package
./mvnw.cmd -pl order-service,inventory-service -am test
```
