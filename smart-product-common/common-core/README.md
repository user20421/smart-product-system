# common-core

[公共模块总览](../README.md) · [项目总览](../../README.md)

轻量基础模型模块，不包含业务服务或数据库依赖。

## 提供能力

- `ApiResponse`：统一成功与错误响应结构。
- `PageResponse`、`PageWindow`：页码分页模型。
- `CursorPageResponse`、`SortCursor`：游标分页模型与游标处理。
- `BusinessException`：携带 HTTP 状态和业务错误码的异常。
- `InternalServiceSecurity`：内部请求头名称及本地开发默认凭证常量。

## 使用边界

- API 模块使用这些模型定义稳定的 Feign 契约。
- `common-web` 使用响应和异常模型实现统一 MVC 错误处理。
- Gateway 可复用核心模型，但响应式鉴权与过滤器由 Gateway 自己实现。
- 生产环境通过 `INTERNAL_SERVICE_TOKEN` 替换本地默认内部凭证。

修改通用响应字段、游标格式或安全常量会影响多个服务，必须执行完整依赖模块回归。

## 构建

```powershell
./mvnw.cmd -pl smart-product-common/common-core -am package
```
