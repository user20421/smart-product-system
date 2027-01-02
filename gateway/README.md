# gateway

[返回项目总览](../README.md)

Gateway 是系统唯一业务入口，负责服务路由、管理员与会员身份校验、跨域、安全响应头、维护模式和入口限流。

- 默认地址：`127.0.0.1:8080`
- 技术：Spring Cloud Gateway、WebFlux、Reactive Redis、Nacos、Sentinel
- 数据存储：不直接访问 MySQL；Redis 仅用于登录会话校验
- 启动类：`com.smart.gateway.GatewayApplication`

## 请求处理

1. 清理外部伪造的身份请求头。
2. 放行登录、注册、公开商品等公开路径。
3. 拒绝外部访问 `/api/internal/**`。
4. 校验 JWT 签名、签发方、受众和过期时间。
5. 根据 JWT ID 查询 Redis 中的 `auth:access:*` 会话，确认会话仍有效。
6. 校验管理员或会员路径权限，并向下游传递受信任的身份请求头。

Redis 会话存储异常时返回 `503 AUTH_SERVICE_UNAVAILABLE`，不会仅凭 JWT 绕过会话校验。会话不存在或失效返回 `401`，由前端引导重新登录。

## 路由

| 路由 | 下游服务 |
| --- | --- |
| `/api/auth/**`、`/api/member/**`、`/api/admin/users/**` | `user-service` |
| `/api/open/products/**`、`/api/open/files/**` | `catalog-service` |
| `/api/open/categories/**`、`/api/open/brands/**`、`/api/open/promotions/**` | `catalog-service` |
| `/api/admin/products/**`、`/api/admin/files/**`、`/api/admin/categories/**`、`/api/admin/brands/**`、`/api/admin/skus/**` | `catalog-service` |
| `/api/admin/inventory/**`、`/api/admin/warehouses/**` | `inventory-service` |
| `/api/orders/**`、`/api/cart/**`、`/api/admin/orders/**`、`/api/admin/after-sales/**` | `order-service` |
| `/api/member/ai/**` | `ai-service` |
| `/api/admin/after-sales/assistant/**` | `ai-service` |

完整路由以 [application.yml](src/main/resources/application.yml) 为准。普通请求默认响应超时 10 秒，会员 AI 路由 60 秒，智能售后审核路由 240 秒，商品全量重建路由 300 秒。

## 运维能力

- **维护模式**：`maintenance.enabled=true` 时业务请求返回 `503 SYSTEM_MAINTENANCE`，健康检查保持可用。
- **跨域**：开发默认允许 Vite 地址；生产必须通过 `FRONTEND_ORIGINS` 指定真实前端域名。
- **限流**：Sentinel 规则通过 Nacos 的 `SENTINEL_GROUP` 下发，触发时返回 HTTP 429。
- **安全响应头**：统一补充内容类型、iframe 和 Referrer 等安全策略。

## 智能售后路由

`/api/admin/after-sales/assistant/**` 优先转发到 `ai-service`，避免被订单服务的普通售后路由截获。GET 要求 `order:view`，其他方法要求 `order:manage`；管理员通配权限可通过，普通会员返回 403。

## 主要配置

- `NACOS_SERVER_ADDR`、`NACOS_NAMESPACE`、`NACOS_USERNAME`、`NACOS_PASSWORD`
- `REDIS_HOST`、`REDIS_PORT`、`REDIS_PASSWORD`
- `JWT_SECRET`，必须与 `user-service` 保持一致
- `FRONTEND_ORIGINS`、`MAINTENANCE_ENABLED`
- `SENTINEL_ENABLED`、`SENTINEL_DASHBOARD`、`SENTINEL_CLIENT_IP`、`SENTINEL_TRANSPORT_PORT`

本地 Sentinel 默认关闭；生产是否启用由部署环境决定。

## 构建与测试

```powershell
./mvnw.cmd -pl gateway -am -DskipTests package
./mvnw.cmd -pl gateway -am test
java -jar gateway/target/gateway-0.0.1-SNAPSHOT.jar
```

测试覆盖身份校验、会话故障、维护模式和安全响应头。完整验证及故障演练见 [测试指南](../docs/testing.md) 和 [运维指南](../docs/operations.md)。
