# smart-product-common

[返回项目总览](../README.md)

公共技术能力父模块，统一管理与业务无关的响应模型、Web 基础设施、MyBatis-Plus 配置和测试资源。所有子模块均为 JAR，不独立启动。

## 子模块

| 模块 | 职责 | 主要使用方 |
| --- | --- | --- |
| [common-core](common-core/README.md) | 通用响应、分页、游标、异常和内部安全常量 | API 模块、Gateway、其他公共模块 |
| [common-web](common-web/README.md) | MVC 异常处理、Long JSON 序列化和内部接口安全 | 各 Servlet 业务服务 |
| [common-mybatis](common-mybatis/README.md) | 分页、乐观锁和审计字段自动填充 | 使用 MyBatis-Plus 的服务 |
| [common-test](common-test/README.md) | 集成测试注解及中间件资源生命周期 | 各服务测试 |

## 依赖原则

- 公共模块只保存跨服务稳定能力，商品、订单等业务规则留在所属服务。
- `common-core` 保持轻量，避免反向依赖 Web、数据库或具体服务。
- `common-web` 面向 Spring MVC；Gateway 的 WebFlux 安全逻辑由自身维护。
- 修改公共行为后运行所有受影响模块测试，不能只验证公共模块自身编译。

## 构建

```powershell
./mvnw.cmd -pl smart-product-common -am package
```

完整共享环境与隔离环境验证见 [测试指南](../docs/testing.md)。
