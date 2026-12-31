# common-web

[公共模块总览](../README.md) · [项目总览](../../README.md)

Spring MVC 服务的公共 Web 自动配置模块。

## 提供能力

- 注册 `GlobalExceptionHandler`，统一处理业务异常、参数校验、JSON 格式错误、上传过大、数据库访问异常和未处理异常。
- 将 `Long` 序列化为 JSON 字符串，避免 JavaScript 丢失长整型精度。
- 注册 `InternalApiSecurityFilter`，保护 `/api/internal/*`。
- 使用常量时间比较校验 `X-Internal-Token`，失败返回 `401 INTERNAL_UNAUTHORIZED`。
- 提供 SkyWalking TraceId 和 JSON 日志所需依赖。

内部接口安全默认开启，可通过 `security.internal.enabled` 控制；凭证配置键为 `security.internal.token`，部署时由 `INTERNAL_SERVICE_TOKEN` 注入。

## 使用方

`catalog-service`、`user-service`、`inventory-service`、`order-service` 和 `ai-service`。

Gateway 使用 WebFlux，其入口鉴权、内部路径拦截和响应式错误处理位于 Gateway 模块自身。

## 错误响应

统一响应沿用 `ApiResponse`。数据库访问异常返回 `503 DATA_ACCESS_UNAVAILABLE`，唯一键冲突返回 `409 DATA_CONFLICT`，参数错误返回 400，未处理异常返回 500。

## 构建与验证

```powershell
./mvnw.cmd -pl smart-product-common/common-web -am package
./mvnw.cmd -pl catalog-service,user-service,inventory-service,order-service,ai-service -am test
```
