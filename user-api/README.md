# user-api

[返回项目总览](../README.md)

用户服务的 Feign 契约与 DTO 模块，打包为 JAR，不独立运行。

## 契约

`UserClient` 对应 `user-service` 的 `/api/internal/members`：

```text
GET /api/internal/members/{memberId}/addresses/{addressId}
```

返回 `AddressDTO`，供下单时读取并校验会员收货地址。当前使用方为 `order-service`。

`UserApiConfiguration` 自动添加 `X-Internal-Token` 和 `X-Internal-Service` 请求头，服务端据此校验内部调用身份。

## 维护约束

- 接口实现位于 [user-service](../user-service/README.md)。
- 地址数据仍由 `user-service` 独占，调用方不直接访问用户数据库。
- 修改路径、请求参数或 DTO 字段时，必须同步检查订单下单流程与相关集成测试。

## 构建与验证

```powershell
./mvnw.cmd -pl user-api -am package
./mvnw.cmd -pl order-service -am test
```
