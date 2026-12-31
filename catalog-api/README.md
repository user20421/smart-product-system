# catalog-api

[返回项目总览](../README.md)

商品服务的 Feign 契约与数据传输对象模块，打包为 JAR，不独立运行。

## 契约

| 客户端 | 路径 | 用途 |
| --- | --- | --- |
| `ProductClient` | `/api/internal/products` | 根据 SKU ID 查询内部商品信息 |
| `StorefrontProductClient` | `/api/open/products` | 商城商品页码查询和详情查询 |
| `PromotionClient` | `/api/open/promotions` | 查询当前抢购窗口及活动商品 |

DTO 包括 SKU、规格、商城商品、活动窗口、活动商品和活动 SKU。接口定义以 `src/main/java/com/smart/product/api` 为准。

## 使用方

- `order-service`：下单时读取 SKU 与活动价格快照。
- `ai-service`：查询商城商品和当前活动。
- `catalog-service`：复用契约 DTO，并实现对应 HTTP 接口。

`CatalogApiConfiguration` 为 Feign 请求添加：

- `X-Internal-Token`：内部服务凭证。
- `X-Internal-Service`：调用方服务名。

服务提供方、调用方和 DTO 必须在同一变更中保持兼容。新增可选字段优先于修改既有字段语义；破坏性变更需要同步检查所有使用方。

## 构建

```powershell
./mvnw.cmd -pl catalog-api -am package
```

运行完整回归：

```powershell
./mvnw.cmd -pl order-service,ai-service -am test
```
