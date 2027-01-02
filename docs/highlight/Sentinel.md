# Sentinel：限流、熔断与明确降级

## 1. 使用方式

项目使用 Spring Cloud Alibaba Sentinel，规则文件集中在 `deploy/sentinel/rules/`，发布后由 Nacos 动态下发。

Sentinel 默认关闭，通过 `SENTINEL_ENABLED=true` 启用，避免开发环境无意中触发保护规则。

## 2. 网关登录限流

网关将管理员登录、会员登录和会员注册归为 `auth-endpoints`：

- 阈值：每秒 5 个请求。
- 超限响应：HTTP 429。
- 返回码：`RATE_LIMITED`。
- 用途：减少恶意尝试和突发流量对认证服务的冲击。

配置：`gateway-sentinel-api.json`、`gateway-sentinel-flow.json`。

## 3. 商品查询保护

当 Redis 不可用时，商品查询会回源 MySQL。为避免大量请求同时打到数据库，系统增加两层保护：

1. 本地信号量最多允许 32 个并发查询，获取许可最多等待 200 ms。
2. Sentinel 对 `catalog:mysql:public` 和 `catalog:mysql:promotion` 分别设置 20 QPS 限流。

被保护后返回 HTTP 429 和 `CATALOG_READ_BUSY`，让请求快速失败，而不是持续堆积。

## 4. 库存调用熔断

订单服务调用库存服务时使用 Sentinel 熔断规则：

| 参数 | 配置 |
| --- | --- |
| 资源 | `inventory-service` |
| 策略 | 异常比例 |
| 统计窗口 | 10 秒 |
| 最少请求数 | 5 |
| 异常比例阈值 | 50% |
| 熔断时长 | 15 秒 |

熔断期间，请求不再持续穿透到故障库存服务。`RemoteCallExecutor` 将熔断异常转换为 HTTP 503 和 `CIRCUIT_BREAKER_OPEN`，超时则单独返回 `REMOTE_TIMEOUT`。

## 5. 工程价值

- 规则与代码分离，可通过 Nacos 动态调整和恢复。
- 网关、商品读库和远程服务调用分别设置保护。
- 限流、熔断、超时和业务异常使用不同错误语义。
- 降级只负责阻止故障扩散，库存补偿和业务对账仍由可靠状态机制负责。

对应实验见 `Sentinel_实验.md`。
