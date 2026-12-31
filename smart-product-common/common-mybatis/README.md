# common-mybatis

[公共模块总览](../README.md) · [项目总览](../../README.md)

MyBatis-Plus 公共自动配置模块，服务于商品、用户、库存和订单数据库模块。

## 提供能力

- `PaginationInnerInterceptor`：MySQL 分页支持。
- `OptimisticLockerInnerInterceptor`：基于 `@Version` 的乐观锁支持。
- `AuditMetaObjectHandler`：自动填充 `createdAt`、`createdBy`、`updatedAt`、`updatedBy`。

各服务仍独立管理自己的数据源、Flyway 迁移、Mapper、实体和事务边界。

## 使用约束

- 深分页不能仅依赖内存分页，具体索引、延迟关联或游标查询由所属服务实现。
- 审计填充不替代业务时间语义；商品搜索版本所需的 `updated_at` 必须在商品变更时强制刷新。
- 乐观锁只适用于带版本字段的更新，订单状态流转等业务仍使用明确的条件更新。

## 构建与验证

```powershell
./mvnw.cmd -pl smart-product-common/common-mybatis -am package
./mvnw.cmd -pl catalog-service,user-service,inventory-service,order-service -am test
```
