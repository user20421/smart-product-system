# 索引设计

本文档依据当前 Flyway 迁移脚本和 Elasticsearch 映射代码整理，说明各业务索引的字段顺序、用途和设计原因。

## 1. 设计概览

项目中的索引分为两部分：

- MySQL：使用 InnoDB 的主键索引、唯一索引和普通二级索引，其中大量采用联合索引。
- Elasticsearch：使用商品检索索引，承担全文搜索、精确筛选、价格区间和排序。

MySQL 索引的主要业务目的：

1. 根据主键快速定位记录。
2. 保证业务编号、账号、请求号和关联关系唯一。
3. 支撑列表查询中的筛选、关联和排序。
4. 支撑基于时间与 ID 的稳定排序和游标分页。
5. 支撑 Outbox、库存补偿等后台任务扫描。
6. 支撑售后审核审计和明细查询。

## 2. 设计原则

### 2.1 主键索引

所有业务表均设置主键。InnoDB 主键是聚簇索引，通过主键可以直接定位整行记录，适用于详情查询、按 ID 更新和外键关联。

### 2.2 唯一索引

唯一索引同时承担查询加速和业务约束，例如：

- 订单号、支付号、售后单号、退款号唯一。
- 后台用户名、会员用户名和手机号唯一。
- `member_id + request_no` 防止重复下单、支付和提交售后。
- `warehouse_id + sku_id` 保证同一仓库的同一 SKU 只有一条库存记录。
- `spu_id + spec_fingerprint` 防止同一 SPU 出现重复规格。

数据库唯一约束是并发场景下的最终防线，应用层仍会提前检查并返回明确的业务错误。

### 2.3 联合索引

联合索引按照实际查询条件、排序字段和字段区分度设计，并遵循最左前缀原则。

例如：

```sql
(member_id, status, created_at)
```

适合以下查询：

```sql
WHERE member_id = ? AND status = ?
ORDER BY created_at DESC;
```

如果完全跳过 `member_id`，该索引通常不能按预期发挥作用。

### 2.4 排序与游标分页

商品、订单和售后列表使用时间与 ID 联合索引。`id` 作为时间相同情况下的稳定次序，避免分页时记录重复或遗漏。

典型的下一页条件为：

```sql
WHERE deleted = 0
  AND (created_at < ? OR (created_at = ? AND id < ?))
ORDER BY created_at DESC, id DESC
LIMIT ?;
```

对应索引：

```sql
(deleted, created_at, id)
```

页码入口还配合最大结果窗口限制，避免任意深页访问拖慢数据库。

### 2.5 后台任务扫描

定时任务只查询符合状态且已到执行时间的记录，因此将状态和时间放在联合索引前部，避免每次全表扫描。

### 2.6 跨库关联

商品、用户、库存和订单分库维护。跨库 ID 只保留逻辑关联，不建立跨库外键；库内关联使用外键及相应索引。

## 3. 商品数据库 `smart_product_catalog`

### 3.1 `product_category`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 分类详情和关联查询 |
| `idx_category_parent` | `parent_id, deleted, status, sort` | 联合索引 | 查询指定父分类下的有效子分类并排序 |
| `idx_category_name` | `parent_id, name, deleted` | 联合索引 | 在同级分类中按名称查询和校验 |

### 3.2 `product_brand`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 品牌详情和 SPU 关联 |
| `idx_brand_name` | `name, deleted` | 联合索引 | 按中文名称查询品牌 |
| `idx_brand_english_name` | `english_name, deleted` | 联合索引 | 按英文名称查询品牌 |
| `idx_brand_status_sort` | `status, deleted, sort, id` | 联合索引 | 品牌列表筛选与稳定排序 |

### 3.3 `product_spu`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | SPU 详情和 SKU 关联 |
| `uk_spu_no` | `spu_no` | 唯一索引 | SPU 编号唯一及精确查询 |
| `idx_spu_category_status` | `category_id, status, deleted` | 联合索引 | 按分类和状态筛选商品 |
| `idx_spu_brand_status` | `brand_id, status, deleted` | 联合索引 | 按品牌和状态筛选商品 |
| `idx_spu_name` | `name, deleted` | 联合索引 | 按商品名称查询 |
| `idx_spu_updated_id` | `updated_at, id` | 联合索引 | 按更新时间和 ID 排序、分页 |
| `idx_spu_category_page` | `category_id, status, deleted, updated_at, id` | 联合索引 | 分类商品筛选与稳定分页 |
| `idx_spu_brand_page` | `brand_id, status, deleted, updated_at, id` | 联合索引 | 品牌商品筛选与稳定分页 |
| `idx_spu_deleted_updated_id` | `deleted, updated_at, id` | 联合索引 | 有效商品列表的稳定排序与游标分页 |

分页相关索引由 `V12__optimize_pagination_indexes.sql` 和 `V13__optimize_deleted_pagination.sql` 增加。

### 3.4 `product_sku`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | SKU 详情及跨库逻辑关联 |
| `uk_sku_no` | `sku_no` | 唯一索引 | SKU 编号唯一及精确查询 |
| `uk_sku_barcode` | `barcode` | 唯一索引 | 非空条码唯一及查询 |
| `uk_spu_spec_fingerprint` | `spu_id, spec_fingerprint` | 唯一索引 | 防止同一 SPU 出现重复规格 |
| `idx_sku_spu_status` | `spu_id, status, deleted` | 联合索引 | 查询某 SPU 下指定状态的 SKU |

### 3.5 `product_sku_spec`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 规格明细定位 |
| `uk_sku_spec_name` | `sku_id, spec_name` | 唯一索引 | 同一 SKU 下规格名称唯一，并加速 SKU 规格查询 |
| `idx_sku_spec_value` | `spec_name, spec_value` | 联合索引 | 按规格名称和值查询 |

### 3.6 `product_outbox`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 发件箱记录定位 |
| `uk_product_outbox_event_id` | `event_id` | 唯一索引 | 事件 ID 唯一和事件幂等 |
| `idx_product_outbox_publish` | `status, next_retry_at` | 联合索引 | 扫描待发布和到期重试事件 |
| `idx_product_outbox_aggregate` | `aggregate_id, created_at` | 联合索引 | 查询某个商品的事件历史 |
| `idx_product_outbox_cleanup` | `status, published_at, id` | 联合索引 | 分批定位并清理已发布历史事件 |

## 4. 用户与权限数据库 `smart_product_system`

### 4.1 `sys_user`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 用户详情和角色关联 |
| `uk_sys_user_username` | `username` | 唯一索引 | 登录名唯一及登录查询 |
| `idx_sys_user_status` | `status, deleted` | 联合索引 | 按状态筛选有效后台用户 |

### 4.2 `sys_role`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 角色详情和关系查询 |
| `uk_sys_role_code` | `code` | 唯一索引 | 角色编码唯一及精确查询 |

### 4.3 `sys_permission`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 权限详情和关系查询 |
| `uk_sys_permission_code` | `code` | 唯一索引 | 权限编码唯一及鉴权查询 |
| `idx_sys_permission_parent` | `parent_id, status, deleted, sort` | 联合索引 | 查询有效权限树并排序 |

### 4.4 `sys_user_role`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 关系记录定位 |
| `uk_sys_user_role` | `user_id, role_id` | 唯一索引 | 用户角色关系防重，并查询用户角色 |
| `idx_sys_user_role_role` | `role_id` | 普通索引 | 反向查询角色下的用户及支撑外键 |

### 4.5 `sys_role_permission`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 关系记录定位 |
| `uk_sys_role_permission` | `role_id, permission_id` | 唯一索引 | 角色权限关系防重，并查询角色权限 |
| `idx_sys_role_permission_permission` | `permission_id` | 普通索引 | 反向查询权限对应角色及支撑外键 |

### 4.6 `member_user`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 会员详情及订单逻辑关联 |
| `uk_member_username` | `username` | 唯一索引 | 会员登录名唯一及登录查询 |
| `uk_member_phone` | `phone` | 唯一索引 | 手机号唯一及手机号登录查询 |

### 4.7 `member_address`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 地址详情和修改 |
| `idx_member_address_member` | `member_id, deleted, is_default` | 联合索引 | 查询会员有效地址及默认地址 |

## 5. 库存数据库 `smart_product_inventory`

### 5.1 `warehouse`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 仓库详情和库存关联 |
| `uk_warehouse_code` | `code` | 唯一索引 | 仓库编码唯一及精确查询 |
| `idx_warehouse_status` | `status, deleted` | 联合索引 | 查询有效仓库 |

### 5.2 `inventory_stock`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 库存记录定位 |
| `uk_stock_warehouse_sku` | `warehouse_id, sku_id` | 唯一索引 | 库存记录唯一，并加速按仓库和 SKU 原子更新 |
| `idx_stock_sku` | `sku_id, deleted` | 联合索引 | 查询某 SKU 在各仓库的有效库存 |

### 5.3 `inventory_flow`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 流水定位 |
| `uk_inventory_flow_no` | `flow_no` | 唯一索引 | 流水号唯一及精确查询 |
| `uk_inventory_request_no` | `request_no` | 唯一索引 | 库存操作请求幂等防重 |
| `idx_flow_warehouse_sku` | `warehouse_id, sku_id, created_at` | 联合索引 | 按仓库、SKU 和时间查询库存流水 |
| `idx_flow_created_at` | `created_at` | 普通索引 | 按时间扫描和查询流水 |

## 6. 订单数据库 `smart_product_order`

### 6.1 `order_info`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 订单详情和明细关联 |
| `uk_order_no` | `order_no` | 唯一索引 | 订单号唯一及精确查询 |
| `uk_order_member_request` | `member_id, request_no` | 唯一索引 | 下单请求幂等防重 |
| `uk_order_tracking_no` | `tracking_no` | 唯一索引 | 非空物流单号唯一及查询 |
| `idx_order_member_created` | `member_id, created_at` | 联合索引 | 查询会员订单并按时间排序 |
| `idx_order_member_status` | `member_id, status, created_at` | 联合索引 | 查询会员指定状态订单 |
| `idx_order_created_id` | `created_at, id` | 联合索引 | 全量订单的时间与 ID 稳定排序 |
| `idx_order_status_created_id` | `status, created_at, id` | 联合索引 | 按状态筛选并稳定分页 |
| `idx_order_deleted_created_id` | `deleted, created_at, id` | 联合索引 | 有效订单列表的稳定排序与游标分页 |

### 6.2 `order_item`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 明细详情和售后明细关联 |
| `idx_order_item_order` | `order_id` | 普通索引 | 查询订单全部商品明细 |
| `idx_order_item_sku` | `sku_id` | 普通索引 | 按 SKU 查询订单明细 |

### 6.3 `payment_record`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 支付记录定位 |
| `uk_payment_no` | `payment_no` | 唯一索引 | 支付流水号唯一及查询 |
| `uk_payment_order` | `order_id` | 唯一索引 | 一笔订单只保留一条支付成功记录 |
| `uk_payment_member_request` | `member_id, request_no` | 唯一索引 | 支付请求幂等防重 |
| `idx_payment_member_created` | `member_id, created_at` | 联合索引 | 查询会员支付记录并排序 |

### 6.4 `cart_item`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 购物车明细定位 |
| `uk_cart_member_sku` | `member_id, sku_id` | 唯一索引 | 同一会员的同一 SKU 只占一行，并加速查询更新 |
| `idx_cart_member` | `member_id, selected` | 联合索引 | 查询会员全部或已勾选购物车商品 |

### 6.5 `after_sale`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 售后详情和明细关联 |
| `uk_after_sale_no` | `after_sale_no` | 唯一索引 | 售后单号唯一及查询 |
| `uk_after_sale_member_request` | `member_id, request_no` | 唯一索引 | 售后申请请求幂等防重 |
| `idx_after_sale_order` | `order_id` | 普通索引 | 查询订单的售后记录 |
| `idx_after_sale_member_created` | `member_id, created_at` | 联合索引 | 查询会员售后记录并排序 |
| `idx_after_sale_status_created` | `status, created_at` | 联合索引 | 按售后状态筛选和排序 |
| `idx_after_sale_created_id` | `created_at, id` | 联合索引 | 售后列表稳定排序与分页 |
| `idx_after_sale_deleted_created_id` | `deleted, created_at, id` | 联合索引 | 有效售后列表的稳定排序与游标分页 |

### 6.6 `after_sale_item`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 售后明细定位 |
| `uk_after_sale_item` | `after_sale_id, order_item_id` | 唯一索引 | 同一售后单内订单明细防重，并查询售后明细 |
| `idx_after_sale_item_order_item` | `order_item_id` | 普通索引 | 反向查询订单明细的售后记录 |
| `idx_after_sale_item_sku` | `sku_id` | 普通索引 | 按 SKU 查询售后明细 |

### 6.7 `refund_record`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 退款记录定位 |
| `uk_refund_no` | `refund_no` | 唯一索引 | 退款流水号唯一及查询 |
| `uk_refund_after_sale` | `after_sale_id` | 唯一索引 | 一个售后单只保留一条退款成功记录 |

### 6.8 `order_inventory_recovery`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 补偿记录定位 |
| `uk_order_inventory_recovery_order` | `order_no` | 唯一索引 | 一个订单只保留一条库存补偿状态记录 |
| `idx_order_inventory_recovery_scan` | `status, next_retry_at` | 联合索引 | 扫描待处理和到期重试的补偿任务 |

### 6.9 `after_sale_assistant_setting`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 定位单行助手配置 |

该表按 `id = 1` 单行配置使用，数据量极小，不需要额外查询索引。

### 6.10 `after_sale_review_audit`

| 索引 | 字段 | 类型 | 目的 |
| --- | --- | --- | --- |
| `PRIMARY` | `id` | 主键 | 审计记录定位及顺序读取 |
| `idx_after_sale_review_audit_review` | `review_id, id` | 联合索引 | 按审核流程 ID 顺序查询完整时间线 |
| `idx_after_sale_review_audit_sale` | `after_sale_id, id` | 联合索引 | 查询某个售后单的审核历史 |
| `idx_after_sale_review_audit_admin` | `admin_id, created_at` | 联合索引 | 按管理员和时间查询审核记录 |

## 7. Elasticsearch 商品索引

索引名称默认为 `products`，由 `ProductSearchIndexInitializer` 创建或更新映射。当前开发部署配置为 1 个主分片、0 个副本，商品 ID 作为文档 ID，并使用外部版本控制避免旧消息覆盖新数据。

### 7.1 商品文档字段

| 字段 | 映射类型 | 检索用途 |
| --- | --- | --- |
| `id` | 文档 ID | 精确定位商品文档 |
| `version` | 外部版本 | 控制事件更新顺序 |
| `spuNo` | `Keyword` | SPU 编号精确匹配 |
| `name` | `Text` | 商品名称分词搜索 |
| `subTitle` | `Text` | 副标题分词搜索 |
| `mainImage` | `Keyword, index=false` | 只保存图片地址，不参与检索 |
| `categoryId` | `Long` | 分类精确筛选 |
| `categoryName` | `Keyword` | 分类名称精确匹配 |
| `categoryPath` | `Long` | 按分类路径筛选子级商品 |
| `brandId` | `Long` | 品牌精确筛选 |
| `brandName` | `Keyword` | 品牌名称精确匹配 |
| `status` | `Keyword` | 上下架状态筛选 |
| `minPrice`、`maxPrice` | `Scaled_Float(100)` | 价格区间筛选和展示 |
| `publishedAt`、`updatedAt` | `Date` | 时间查询和稳定排序 |
| `skus` | `Nested` | 独立查询商品下的 SKU |

### 7.2 SKU 与规格字段

| 字段 | 映射类型 | 检索用途 |
| --- | --- | --- |
| `skus.id` | `Long` | SKU 精确关联 |
| `skus.skuNo` | `Keyword` | SKU 编号精确匹配 |
| `skus.skuName` | `Text` | SKU 名称分词搜索 |
| `skus.price`、`marketPrice` | `Scaled_Float(100)` | SKU 价格查询 |
| `skus.barcode` | `Keyword` | 条码精确匹配 |
| `skus.imageUrl` | `Keyword, index=false` | 只保存，不参与检索 |
| `skus.status` | `Keyword` | SKU 状态筛选 |
| `skus.specs` | `Nested` | 独立匹配 SKU 规格 |
| `skus.specs.name`、`value` | `Keyword` | 规格名称和值精确筛选 |

`Nested` 用于避免同一商品不同 SKU 的规格被错误地交叉组合。例如，一个 SKU 是“黑色、256GB”，另一个 SKU 是“白色、512GB”，嵌套查询可以避免把不同 SKU 的值拼成一个不存在的规格组合。

MySQL 商品表没有额外建立全文索引，商城全文检索由 Elasticsearch 承担；MySQL 继续作为商品事实数据源。

## 8. 索引维护注意事项

- 新查询应优先复用已有联合索引，避免创建字段顺序不同但用途重复的索引。
- 修改列表筛选或排序规则时，需要同时检查索引字段顺序。
- 新增唯一索引前，应先检查历史数据是否已存在重复值。
- 索引会占用磁盘并增加写入成本，不为低价值或几乎不使用的查询添加索引。
- 结构变更统一通过 Flyway 迁移，不在各环境手工增加索引。
- 是否实际使用索引应结合真实 SQL、数据分布和 `EXPLAIN` 结果判断，不能只依据索引名称推断。
