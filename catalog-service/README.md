# catalog-service

[返回项目总览](../README.md)

商品中心负责分类、品牌、SPU/SKU、商品图片、商城搜索和限时抢购，并提供商品与活动的 Feign 契约实现。

- 默认地址：`127.0.0.1:8081`
- 数据库：`smart_product_catalog`
- 依赖：MySQL 主从、Redis/Redisson、RabbitMQ、Elasticsearch、Nacos
- 服务调用：通过 [inventory-api](../inventory-api/README.md) 查询 SKU 可用库存
- 启动类：`com.smart.catalog.CatalogServiceApplication`

## 接口分组

| 接口前缀 | 用途 |
| --- | --- |
| `/api/open/products/**` | 商城商品详情、页码搜索和游标搜索 |
| `/api/open/categories/tree`、`/api/open/brands` | 公开分类树和品牌列表 |
| `/api/open/promotions/current` | 当前抢购活动 |
| `/api/open/files/**` | 本地存储图片读取 |
| `/api/admin/categories/**`、`/api/admin/brands/**` | 分类和品牌管理 |
| `/api/admin/products/**`、`/api/admin/skus/**` | SPU/SKU 管理、上下架和全量索引重建 |
| `/api/admin/files/images` | 商品图片上传 |
| `/api/internal/products/**` | 内部 SKU 查询，由服务凭证保护 |

## 数据所有权

Flyway 迁移位于 `src/main/resources/db/migration`，核心表包括：

- `product_category`、`product_brand`
- `product_spu`、`product_sku`、`product_sku_spec`
- `product_outbox`

其他服务通过 API 获取商品信息，不直接修改商品库。

## 搜索与分页

- `SEARCH_BACKEND=elasticsearch`：默认路径，商品事件经 RabbitMQ 同步到 ES。
- `SEARCH_BACKEND=mysql`：直接查询 MySQL，商品公开搜索、分类树和品牌列表优先读从库。
- 从库复制线程异常、延迟超过 `MYSQL_REPLICA_MAX_LAG_SECONDS` 或查询失败时回退主库。
- ES 游标查询使用 `search_after`；MySQL 深页使用延迟关联，页码查询保留总数，游标查询不执行全量计数。
- 商品更新时间的微秒值作为 ES 外部版本，避免旧事件覆盖新数据。
- 文档缺失且删除标记导致版本冲突时，仅在确认文档不存在后将外部版本推进一位补写；已有新文档时仍忽略旧事件。该恢复路径有真实 ES 集成测试覆盖。

## 消息与恢复

- 商品变更先在 MySQL 记录 Outbox，再由发布任务发送消息。
- RabbitMQ 使用持久化交换机、队列和消息，开启 publisher confirms/returns 与 `mandatory` 路由返回。
- Nack、路由失败或超时保留为待重试状态；消费重试耗尽后进入 `product.search.dead-letter.queue`。
- `POST /api/admin/products/reindex` 用于声明拓扑并从 MySQL 全量重建事件和索引。
- 正常启动不重复生成全量事件；索引缺失或 `SEARCH_REBUILD_ON_STARTUP=true` 时才自动重建。
- 已发布 Outbox 默认保留 7 天并分批清理，未完成事件不清理。

## 缓存与抢购

- 分类、品牌和商城总数使用带 TTL 的 Redis 缓存；商品事务提交后执行缓存失效。
- 缓存删除失败会重试，服务启动时清理旧公共缓存。
- Redis 故障时公开查询回源 MySQL，本地信号量限制回源并发和等待时间。
- 抢购每 30 分钟选择 3 个 SPU，全部 SKU 七折；固定种子保证同一窗口选品一致。
- 抢购缓存使用空值短缓存、TTL 抖动和 Redisson 自动续期锁；获锁后再次检查缓存。
- 分布式锁只减少重复重建，数据库事务、唯一约束和幂等逻辑保证最终正确性。

## 图片存储

默认 `STORAGE_TYPE=local`，支持 JPG、PNG、WebP，单张最大 5MB，使用真实图片校验、UUID 对象名和路径穿越防护。

- 容器内路径：`STORAGE_LOCAL_DIR=/app/storage`
- 宿主机 Compose 卷：`LOCAL_STORAGE_DIR`
- 公开前缀：`STORAGE_PUBLIC_BASE_URL=/api/open/files`
- MinIO 模式：`STORAGE_TYPE=minio`，再配置 endpoint、bucket 和访问凭据

生产目录创建、授权和备份见 [部署指南](../docs/deployment.md) 与 [运维指南](../docs/operations.md)。

## 运营巡检接口

`GET /api/internal/products/inspection/search-consistency` 返回搜索一致性数据，`POST /api/internal/products/maintenance/reindex` 复用现有 `ProductService.reindexAll()` 生成全量索引事件，均仅限内部服务凭证调用。

- MySQL 上架商品数、ES 文档数及两者差值。
- 最近 5 个上架商品的 ID、名称、编号、状态和更新时间抽样比对；ES 日期按毫秒与 MySQL 比较，避免精度误报。
- `PENDING` 和 `RETRY` 状态的 Outbox 数量，避免把正常同步延迟直接误判为索引异常。
- MySQL 搜索模式下不访问 Elasticsearch，返回 `backend=mysql` 和 MySQL 上架商品数。

`POST /api/internal/products/maintenance/audit` 追加管理员操作审计，`GET /api/internal/products/maintenance/audit?actionId=...` 按管理员查询时间线。V15 迁移新增 `product_maintenance_audit` 表，记录操作 ID、管理员、状态、预览、工具结果、是否已发起执行和审计时间；不提供更新或删除业务接口。

## 主要配置

- 数据库：`MYSQL_HOST`、`MYSQL_DATABASE`、`MYSQL_USER`、`MYSQL_PASSWORD`
- 从库：`MYSQL_REPLICA_*`
- 搜索：`SEARCH_BACKEND`、`ELASTICSEARCH_URI`、`SEARCH_REBUILD_*`、`SEARCH_OUTBOX_*`
- 缓存：`CATALOG_READ_MAX_CONCURRENT`、`CATALOG_READ_ACQUIRE_TIMEOUT_MS`
- 消息：`RABBITMQ_HOST`、`RABBITMQ_USER`、`RABBITMQ_PASSWORD`、`RABBITMQ_VHOST`
- 图片：`STORAGE_*`、`LOCAL_STORAGE_DIR`

完整默认值见 [application.yml](src/main/resources/application.yml)，非敏感运维值可由 Nacos 下发。

## 构建与测试

```powershell
./mvnw.cmd -pl catalog-service -am -DskipTests package
./mvnw.cmd -pl catalog-service -am test
java -jar catalog-service/target/catalog-service-0.0.1-SNAPSHOT.jar
```

测试覆盖 MySQL/ES 搜索、从库回退、Outbox、消息消费、缓存并发、Redis 故障、Sentinel、图片存储和分页。MinIO 实际上传测试需要显式启用存储或使用 Testcontainers 模式。
