# Sentinel 实验：动态限流与故障熔断

## 1. 实验目的

通过项目现有集成测试验证两件事：

1. Redis 故障导致商品查询回源 MySQL 时，Nacos 下发的 Sentinel 限流规则能够生效，并在移除规则后恢复。
2. 库存服务持续失败时，订单服务能够熔断，停止继续穿透调用，并在故障恢复后自动放行。

实验使用 `TEST_RESOURCE_MODE=testcontainers`，MySQL、Redis、RabbitMQ 和 Nacos 均为测试资源；库存故障由独立 HTTP 桩服务模拟，不修改现有开发数据。

环境：Java 21.0.13.1、Docker 29.10.2、Maven Wrapper。

## 2. 实验一：动态限流与恢复

测试：`CatalogSentinelIntegrationTest.shouldRateLimitMysqlFallbackAndRecover`

### 操作

1. 模拟 Redis 不可用，使促销查询进入 MySQL 回源路径。
2. 向测试 Nacos 发布规则：`catalog:mysql:promotion` 每秒最多 1 次。
3. 请求 `GET /api/open/promotions/current`。
4. 移除规则，再次请求接口。

### 实际结果

| 阶段 | 预期与实际结果 |
| --- | --- |
| 初次正常请求 | HTTP 200 |
| 规则生效后继续请求 | HTTP 429，业务码 `CATALOG_READ_BUSY` |
| Nacos 发布空规则 `[]` | 后续请求恢复 HTTP 200 |

测试结果：**1 项通过，0 失败，0 错误**。

- 测试方法实际耗时：**0.628 秒**。
- 包含 Spring 容器和测试资源的测试类耗时：**37.326 秒**。
- Maven 命令总耗时：**43.349 秒**。

结论：Nacos 规则能够动态改变运行中的限流行为，Redis 回源路径受到保护，移除规则后无需重启应用即可恢复。

## 3. 实验二：库存故障熔断与恢复

测试：`SentinelCircuitBreakerIntegrationTest.shouldOpenCircuitAndRecoverAfterTimeWindow`

测试规则为异常比例熔断：统计窗口 10 秒、最少 3 个请求、异常比例 50%、熔断 1 秒。该规则用于缩短实验时间；项目默认部署规则为最少 5 个请求、熔断 15 秒。

### 操作

1. 配置库存 HTTP 桩持续返回失败。
2. 最多调用 10 次，直到检测到 Sentinel `BlockException`。
3. 记录此时的下游库存请求数，再发起一次调用。
4. 恢复库存桩，等待 1300 ms 后再次调用。

### 实际结果

| 检查点 | 实际结果 |
| --- | --- |
| 持续故障 | 成功检测到熔断异常 |
| 熔断后追加一次业务调用 | 下游库存请求数增量为 **0**，没有继续穿透 |
| 等待 1300 ms 并恢复库存 | 调用成功，下游请求数重新增加 |

测试结果：**1 项通过，0 失败，0 错误**。

- 测试方法实际耗时：**5.706 秒**。
- 包含 Spring 容器和测试资源的测试类耗时：**47.072 秒**。
- Maven 命令总耗时：**53.908 秒**。

结论：熔断期间减少了故障服务的无效请求；经过恢复窗口后，调用能够自动恢复，不需要人工重启订单服务。

## 4. 执行命令

在配置好 Java 21 的 Git Bash 中执行：

```bash
export TEST_RESOURCE_MODE=testcontainers

./mvnw -pl order-service -am \
  -Dtest=SentinelCircuitBreakerIntegrationTest \
  -Dsurefire.failIfNoSpecifiedTests=false test

./mvnw -pl catalog-service -am \
  -Dtest=CatalogSentinelIntegrationTest \
  -Dsurefire.failIfNoSpecifiedTests=false test
```

两次 Maven 命令均返回 `BUILD SUCCESS`。

## 5. 结果说明

本实验验证的是限流、熔断和恢复语义，属于功能与故障演练，不是高并发性能压测。测试方法耗时不包含完整的应用启动过程，因此同时记录测试类总耗时，避免把启动时间误认为限流或熔断耗时。

生产效果仍会受真实 QPS、网络延迟和故障比例影响，应结合监控继续调整规则。
