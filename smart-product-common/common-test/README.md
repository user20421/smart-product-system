# common-test

[公共模块总览](../README.md) · [项目总览](../../README.md)

统一集成测试资源生命周期的测试支持模块，以 `test` scope 引入各服务。

## 使用方式

在测试类上添加 `@IntegrationTest`，该注解组合了：

- JUnit `integration` 标签。
- `TestResourceExtension` 资源生命周期管理。
- 测试类结束后的 Spring Context 清理。

通过 `TestResources` 获取当前测试类专属资源：

- `mysql()`：独立数据库和账号。
- `redis()`：独立 key 前缀，共享环境默认使用 15 号库。
- `rabbitMq()`：独立 Virtual Host 和账号。
- `elasticsearch()`：独立索引。
- `nacos()`：独立配置组。

每个测试类生成带时间戳和随机值的 `runId`，资源结束后自动清理；异常残留超过 `TEST_STALE_RESOURCE_HOURS` 默认 24 小时后由后续测试清理。

## 两种模式

- `TEST_RESOURCE_MODE=shared`：默认，复用开发 Docker 基础设施，为每个测试类隔离逻辑资源。
- `TEST_RESOURCE_MODE=testcontainers`：创建临时容器，提供完全隔离的测试环境。

MinIO 实际上传由 `catalog-service` 的 `ObjectStorageFixture` 管理。共享模式需显式启动 MinIO 并设置 `STORAGE_ENABLED=true`，Testcontainers 模式可自动创建临时存储容器。

## 配置

非默认连接信息通过 `TEST_MYSQL_*`、`TEST_REDIS_*`、`TEST_RABBITMQ_*`、`TEST_ELASTICSEARCH_URI` 和 `TEST_NACOS_*` 注入。Redis 禁止整库清空。

完整命令见 [测试指南](../../docs/testing.md)。

## 构建

```powershell
./mvnw.cmd -pl smart-product-common/common-test -am package
```
