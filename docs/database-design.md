# 数据库表设计

本文档依据各服务当前的 Flyway 迁移脚本整理，覆盖 4 个 MySQL 业务数据库、26 张业务表，并补充 Flyway 迁移历史表。

## 1. 通用约定

- 所有业务表使用 InnoDB 存储引擎，字符集为 `utf8mb4`，排序规则为 `utf8mb4_0900_ai_ci`。
- 主键统一使用 `BIGINT`；智能售后审核审计表使用自增主键。
- 金额使用 `DECIMAL(18, 2)`，避免浮点数精度问题。
- 业务时间使用 `DATETIME(6)`，支持微秒精度。
- `version` 用于乐观锁，`deleted` 用于逻辑删除。
- 跨数据库的业务 ID 仅保留逻辑关联，不建立跨库外键。
- 示例均为说明性数据，不是生产数据。为突出业务字段，部分示例省略公共审计字段。

常用约束缩写：

- `PK`：主键。
- `UK`：唯一约束。
- `FK`：外键。

完整审计字段包括：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `created_at` | `DATETIME(6) NOT NULL` | 创建时间 |
| `created_by` | `BIGINT NOT NULL DEFAULT 0` | 创建人 ID |
| `updated_at` | `DATETIME(6) NOT NULL` | 更新时间 |
| `updated_by` | `BIGINT NOT NULL DEFAULT 0` | 更新人 ID |
| `version` | `INT NOT NULL DEFAULT 0` | 乐观锁版本 |
| `deleted` | `TINYINT NOT NULL DEFAULT 0` | 逻辑删除标记：0 正常，1 已删除 |

## 2. 商品数据库 `smart_product_catalog`

对应服务：`catalog-service`。

### 2.1 `product_category`：商品分类表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 分类 ID |
| `parent_id` | `BIGINT NOT NULL DEFAULT 0` | 父分类 ID，根分类为 0 |
| `name` | `VARCHAR(64) NOT NULL` | 分类名称 |
| `level` | `TINYINT UNSIGNED NOT NULL` | 分类层级，只允许 1～3 |
| `path` | `VARCHAR(512) NOT NULL` | 层级路径，例如 `/1000/1100/` |
| `sort` | `INT NOT NULL DEFAULT 0` | 排序值，不能小于 0 |
| `status` | `VARCHAR(16) NOT NULL` | `ENABLED`、`DISABLED` |
| 完整审计字段 | — | 创建、更新、版本和逻辑删除信息 |

索引与约束：按父分类、状态、排序和名称建立索引；`parent_id >= 0`。

示例：

```json
[
  {"id":1000,"parent_id":0,"name":"数码电器","level":1,"path":"/1000/","sort":10,"status":"ENABLED"},
  {"id":1100,"parent_id":1000,"name":"手机通讯","level":2,"path":"/1000/1100/","sort":10,"status":"ENABLED"}
]
```

### 2.2 `product_brand`：商品品牌表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 品牌 ID |
| `name` | `VARCHAR(64) NOT NULL` | 中文品牌名 |
| `english_name` | `VARCHAR(100) NOT NULL` | 英文品牌名 |
| `logo_url` | `VARCHAR(512) NULL` | 品牌 Logo 地址 |
| `first_letter` | `CHAR(1) NOT NULL` | 品牌首字母，只允许 A～Z |
| `description` | `VARCHAR(500) NULL` | 品牌介绍 |
| `sort` | `INT NOT NULL DEFAULT 0` | 排序值 |
| `status` | `VARCHAR(16) NOT NULL` | `ENABLED`、`DISABLED` |
| 完整审计字段 | — | 创建、更新、版本和逻辑删除信息 |

示例：

```json
[
  {"id":100,"name":"苹果","english_name":"Apple","first_letter":"A","description":"消费电子与智能设备品牌","sort":10,"status":"ENABLED"},
  {"id":200,"name":"华为","english_name":"HUAWEI","first_letter":"H","description":"信息与通信技术品牌","sort":20,"status":"ENABLED"}
]
```

### 2.3 `product_spu`：商品 SPU 表

SPU 表示一类商品，例如“华为 Mate 80”，不区分颜色、容量等销售规格。

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | SPU ID |
| `spu_no` | `VARCHAR(40) NOT NULL UK` | SPU 编号 |
| `category_id` | `BIGINT NOT NULL FK` | 关联 `product_category.id` |
| `brand_id` | `BIGINT NOT NULL FK` | 关联 `product_brand.id` |
| `name` | `VARCHAR(128) NOT NULL` | 商品名称 |
| `sub_title` | `VARCHAR(255) NULL` | 商品副标题 |
| `main_image` | `VARCHAR(512) NULL` | 主图地址 |
| `detail_html` | `MEDIUMTEXT NULL` | 商品详情 HTML |
| `status` | `VARCHAR(24) NOT NULL` | `DRAFT`、`PENDING`、`APPROVED`、`ON_SHELF`、`OFF_SHELF`、`REJECTED` |
| `published_at` | `DATETIME(6) NULL` | 发布时间 |
| 完整审计字段 | — | 创建、更新、版本和逻辑删除信息 |

示例：

```json
[
  {"id":10000,"spu_no":"SPU20260001","category_id":1110,"brand_id":200,"name":"华为 Mate 80","sub_title":"旗舰智能手机","status":"ON_SHELF","published_at":"2027-01-01 09:00:00"},
  {"id":10010,"spu_no":"SPU20260002","category_id":1110,"brand_id":100,"name":"Apple iPhone 17","sub_title":"轻薄设计与高性能芯片","status":"DRAFT","published_at":null}
]
```

### 2.4 `product_sku`：商品 SKU 表

SKU 表示具体可销售规格，例如“256GB、白色”。

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | SKU ID |
| `spu_id` | `BIGINT NOT NULL FK` | 关联 `product_spu.id` |
| `sku_no` | `VARCHAR(40) NOT NULL UK` | SKU 编号 |
| `sku_name` | `VARCHAR(1024) NOT NULL` | SKU 完整名称 |
| `spec_fingerprint` | `CHAR(64) NOT NULL` | 规格组合的 SHA-256 指纹 |
| `price` | `DECIMAL(18,2) NOT NULL` | 销售价，必须大于 0 |
| `market_price` | `DECIMAL(18,2) NULL` | 市场价或划线价 |
| `barcode` | `VARCHAR(32) NULL UK` | 商品条码 |
| `image_url` | `VARCHAR(512) NULL` | SKU 图片地址 |
| `status` | `VARCHAR(16) NOT NULL` | `ENABLED`、`DISABLED` |
| 完整审计字段 | — | 创建、更新、版本和逻辑删除信息 |

同一 SPU 下 `spec_fingerprint` 唯一，用于防止重复规格。

示例：

```json
[
  {"id":20000,"spu_id":10000,"sku_no":"SKU20260001","sku_name":"华为 Mate 80 256GB/白色","price":4999.00,"market_price":5299.00,"barcode":"690000000001","status":"ENABLED"},
  {"id":20010,"spu_id":10000,"sku_no":"SKU20260002","sku_name":"华为 Mate 80 512GB/黑色","price":5499.00,"market_price":5799.00,"barcode":"690000000002","status":"ENABLED"}
]
```

### 2.5 `product_sku_spec`：SKU 规格明细表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 规格明细 ID |
| `sku_id` | `BIGINT NOT NULL FK` | 关联 `product_sku.id`，删除 SKU 时级联删除 |
| `spec_name` | `VARCHAR(32) NOT NULL` | 规格名，例如“颜色” |
| `spec_value` | `VARCHAR(64) NOT NULL` | 规格值，例如“白色” |
| `sort` | `INT NOT NULL` | 展示顺序，必须大于 0 |

同一 SKU 下规格名称唯一。

示例：

```json
[
  {"id":30000,"sku_id":20000,"spec_name":"容量","spec_value":"256GB","sort":1},
  {"id":30001,"sku_id":20000,"spec_name":"颜色","spec_value":"白色","sort":2}
]
```

### 2.6 `product_outbox`：商品事件发件箱表

用于保证商品数据库修改与 RabbitMQ 商品事件最终一致。

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 发件箱记录 ID |
| `event_id` | `VARCHAR(36) NOT NULL UK` | 事件全局 ID |
| `event_type` | `VARCHAR(32) NOT NULL` | 事件类型，例如 `PRODUCT_UPSERT` |
| `aggregate_id` | `VARCHAR(64) NOT NULL` | 聚合对象 ID，本项目中为商品 ID |
| `payload` | `LONGTEXT NOT NULL` | 事件 JSON 内容 |
| `status` | `VARCHAR(16) NOT NULL` | `PENDING`、`RETRY`、`PUBLISHED` |
| `retry_count` | `INT NOT NULL DEFAULT 0` | 已重试次数 |
| `next_retry_at` | `DATETIME(6) NOT NULL` | 下次发送或重试时间 |
| `created_at` | `DATETIME(6) NOT NULL` | 创建时间 |
| `published_at` | `DATETIME(6) NULL` | 发布时间 |
| `version` | `INT NOT NULL DEFAULT 0` | 乐观锁版本 |

示例：

```json
[
  {"id":1,"event_id":"7a3a0a62-84f2-4f5e-bca6-000000000001","event_type":"PRODUCT_UPSERT","aggregate_id":"10000","payload":"{\"productId\":10000}","status":"PENDING","retry_count":0},
  {"id":2,"event_id":"7a3a0a62-84f2-4f5e-bca6-000000000002","event_type":"PRODUCT_UPSERT","aggregate_id":"10010","payload":"{\"productId\":10010}","status":"PUBLISHED","retry_count":1,"published_at":"2027-01-02 10:01:00"}
]
```

## 3. 用户与权限数据库 `smart_product_system`

对应服务：`user-service`。

### 3.1 `sys_user`：后台用户表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 后台用户 ID |
| `username` | `VARCHAR(64) NOT NULL UK` | 登录名 |
| `password_hash` | `VARCHAR(100) NOT NULL` | BCrypt 密码哈希 |
| `nickname` | `VARCHAR(64) NOT NULL` | 用户昵称 |
| `status` | `VARCHAR(16) NOT NULL` | `ENABLED`、`DISABLED` |
| 完整审计字段 | — | 创建、更新、版本和逻辑删除信息 |

示例：

```json
[
  {"id":1,"username":"admin","password_hash":"$2a$10$……","nickname":"系统管理员","status":"ENABLED"},
  {"id":2,"username":"operator","password_hash":"$2a$10$……","nickname":"运营专员","status":"ENABLED"}
]
```

### 3.2 `sys_role`：后台角色表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 角色 ID |
| `code` | `VARCHAR(64) NOT NULL UK` | 角色编码 |
| `name` | `VARCHAR(64) NOT NULL` | 角色名称 |
| `description` | `VARCHAR(255) NULL` | 角色说明 |
| `status` | `VARCHAR(16) NOT NULL` | `ENABLED`、`DISABLED` |
| 完整审计字段 | — | 创建、更新、版本和逻辑删除信息 |

示例：

```json
[
  {"id":1,"code":"ROLE_ADMIN","name":"系统管理员","description":"拥有全部后台权限","status":"ENABLED"},
  {"id":2,"code":"ROLE_OPERATOR","name":"运营人员","description":"负责商品和订单运营","status":"ENABLED"}
]
```

### 3.3 `sys_permission`：权限表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 权限 ID |
| `parent_id` | `BIGINT NOT NULL DEFAULT 0` | 父权限 ID |
| `code` | `VARCHAR(100) NOT NULL UK` | 权限编码 |
| `name` | `VARCHAR(64) NOT NULL` | 权限名称 |
| `type` | `VARCHAR(16) NOT NULL` | `MENU`、`BUTTON`、`API` |
| `path` | `VARCHAR(255) NULL` | 菜单或接口路径 |
| `sort` | `INT NOT NULL DEFAULT 0` | 排序值 |
| `status` | `VARCHAR(16) NOT NULL` | `ENABLED`、`DISABLED` |
| 完整审计字段 | — | 创建、更新、版本和逻辑删除信息 |

示例：

```json
[
  {"id":100,"parent_id":0,"code":"product:view","name":"查看商品","type":"API","path":"/api/admin/products/**","sort":10,"status":"ENABLED"},
  {"id":101,"parent_id":0,"code":"product:manage","name":"管理商品","type":"API","path":"/api/admin/products/**","sort":11,"status":"ENABLED"}
]
```

### 3.4 `sys_user_role`：后台用户—角色关系表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 关系 ID |
| `user_id` | `BIGINT NOT NULL FK` | 关联 `sys_user.id` |
| `role_id` | `BIGINT NOT NULL FK` | 关联 `sys_role.id` |

`user_id + role_id` 唯一；用户或角色删除时级联删除关系。

示例：

```json
[
  {"id":1,"user_id":1,"role_id":1},
  {"id":2,"user_id":2,"role_id":2}
]
```

### 3.5 `sys_role_permission`：角色—权限关系表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 关系 ID |
| `role_id` | `BIGINT NOT NULL FK` | 关联 `sys_role.id` |
| `permission_id` | `BIGINT NOT NULL FK` | 关联 `sys_permission.id` |

`role_id + permission_id` 唯一；角色或权限删除时级联删除关系。

示例：

```json
[
  {"id":1,"role_id":1,"permission_id":1},
  {"id":100,"role_id":2,"permission_id":100}
]
```

### 3.6 `member_user`：商城会员表

会员与后台用户分表，避免两类身份混用。

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 会员 ID |
| `username` | `VARCHAR(64) NOT NULL UK` | 会员登录名 |
| `phone` | `VARCHAR(20) NOT NULL UK` | 手机号 |
| `password_hash` | `VARCHAR(100) NOT NULL` | BCrypt 密码哈希 |
| `nickname` | `VARCHAR(64) NOT NULL` | 会员昵称 |
| `status` | `VARCHAR(16) NOT NULL` | `ENABLED`、`DISABLED` |
| 完整审计字段 | — | 创建、更新、版本和逻辑删除信息 |

示例：

```json
[
  {"id":10001,"username":"member001","phone":"13800000001","password_hash":"$2a$10$……","nickname":"小明","status":"ENABLED"},
  {"id":10002,"username":"member002","phone":"13800000002","password_hash":"$2a$10$……","nickname":"小红","status":"ENABLED"}
]
```

### 3.7 `member_address`：会员收货地址表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 地址 ID |
| `member_id` | `BIGINT NOT NULL FK` | 关联 `member_user.id` |
| `receiver_name` | `VARCHAR(64) NOT NULL` | 收货人姓名 |
| `receiver_phone` | `VARCHAR(20) NOT NULL` | 收货人手机号 |
| `province` | `VARCHAR(32) NOT NULL` | 省份 |
| `city` | `VARCHAR(32) NOT NULL` | 城市 |
| `district` | `VARCHAR(32) NOT NULL` | 区县 |
| `detail` | `VARCHAR(255) NOT NULL` | 详细地址 |
| `is_default` | `TINYINT NOT NULL DEFAULT 0` | 是否默认地址：0 否，1 是 |
| `created_at` | `DATETIME(6) NOT NULL` | 创建时间 |
| `updated_at` | `DATETIME(6) NOT NULL` | 更新时间 |
| `version` | `INT NOT NULL DEFAULT 0` | 乐观锁版本 |
| `deleted` | `TINYINT NOT NULL DEFAULT 0` | 逻辑删除标记 |

示例：

```json
[
  {"id":50001,"member_id":10001,"receiver_name":"小明","receiver_phone":"13800000001","province":"浙江省","city":"杭州市","district":"西湖区","detail":"文三路 100 号","is_default":1},
  {"id":50002,"member_id":10001,"receiver_name":"小明","receiver_phone":"13800000001","province":"上海市","city":"上海市","district":"浦东新区","detail":"世纪大道 200 号","is_default":0}
]
```

## 4. 库存数据库 `smart_product_inventory`

对应服务：`inventory-service`。

### 4.1 `warehouse`：仓库表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 仓库 ID |
| `code` | `VARCHAR(32) NOT NULL UK` | 仓库编码 |
| `name` | `VARCHAR(64) NOT NULL` | 仓库名称 |
| `status` | `VARCHAR(16) NOT NULL` | `ENABLED`、`DISABLED` |
| 完整审计字段 | — | 创建、更新、版本和逻辑删除信息 |

示例：

```json
[
  {"id":1,"code":"WH001","name":"中心仓","status":"ENABLED"},
  {"id":2,"code":"WH002","name":"华东仓","status":"ENABLED"}
]
```

### 4.2 `inventory_stock`：库存表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 库存记录 ID |
| `warehouse_id` | `BIGINT NOT NULL FK` | 关联 `warehouse.id` |
| `sku_id` | `BIGINT NOT NULL` | 逻辑关联商品库的 SKU ID |
| `available_qty` | `BIGINT NOT NULL DEFAULT 0` | 可用库存 |
| `locked_qty` | `BIGINT NOT NULL DEFAULT 0` | 锁定库存 |
| 完整审计字段 | — | 创建、更新、版本和逻辑删除信息 |

`warehouse_id + sku_id` 唯一；可用库存和锁定库存均不能为负数。`sku_id` 属于跨库逻辑关联，不建立数据库外键。

示例：

```json
[
  {"id":1000,"warehouse_id":1,"sku_id":20000,"available_qty":100,"locked_qty":5,"version":3},
  {"id":1100,"warehouse_id":2,"sku_id":20000,"available_qty":30,"locked_qty":0,"version":0}
]
```

### 4.3 `inventory_flow`：库存流水表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 流水 ID |
| `flow_no` | `VARCHAR(40) NOT NULL UK` | 流水号 |
| `request_no` | `VARCHAR(64) NOT NULL UK` | 业务请求号，用于幂等 |
| `warehouse_id` | `BIGINT NOT NULL FK` | 关联 `warehouse.id` |
| `sku_id` | `BIGINT NOT NULL` | SKU ID |
| `biz_type` | `VARCHAR(32) NOT NULL` | 业务类型，例如 `LOCAL_INIT`、`MANUAL`、`ORDER` |
| `operation_type` | `VARCHAR(16) NOT NULL` | `INBOUND`、`OUTBOUND`、`RESERVE`、`RELEASE`、`DEDUCT`、`RESTOCK` |
| `change_qty` | `BIGINT NOT NULL` | 变更数量，入库为正，扣减为负 |
| `before_qty` | `BIGINT NOT NULL` | 变更前数量 |
| `after_qty` | `BIGINT NOT NULL` | 变更后数量 |
| `operator_id` | `BIGINT NOT NULL DEFAULT 0` | 操作人 ID |
| `remark` | `VARCHAR(255) NULL` | 备注 |
| `created_at` | `DATETIME(6) NOT NULL` | 创建时间 |

示例：

```json
[
  {"id":5000,"flow_no":"FLOW20260001","request_no":"OPENING-1000","warehouse_id":1,"sku_id":20000,"biz_type":"LOCAL_INIT","operation_type":"INBOUND","change_qty":100,"before_qty":0,"after_qty":100,"remark":"初始化库存"},
  {"id":5001,"flow_no":"FLOW20260002","request_no":"ORD202701020001","warehouse_id":1,"sku_id":20000,"biz_type":"ORDER","operation_type":"RESERVE","change_qty":-5,"before_qty":100,"after_qty":95,"remark":"订单锁定库存"}
]
```

## 5. 订单数据库 `smart_product_order`

对应服务：`order-service`。

### 5.1 `order_info`：订单主表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 订单 ID |
| `order_no` | `VARCHAR(32) NOT NULL UK` | 订单号 |
| `member_id` | `BIGINT NOT NULL` | 会员 ID |
| `request_no` | `VARCHAR(64) NOT NULL` | 下单请求号 |
| `status` | `VARCHAR(24) NOT NULL` | `PENDING_PAYMENT`、`PAYING`、`PAID`、`SHIPPED`、`COMPLETED`、`CANCELLING`、`CANCELLED` |
| `total_quantity` | `INT NOT NULL` | 商品总数量 |
| `total_amount` | `DECIMAL(18,2) NOT NULL` | 订单总金额 |
| `receiver_name` | `VARCHAR(64) NOT NULL` | 收货人姓名快照 |
| `receiver_phone` | `VARCHAR(20) NOT NULL` | 收货人手机号快照 |
| `province` | `VARCHAR(32) NOT NULL` | 省份快照 |
| `city` | `VARCHAR(32) NOT NULL` | 城市快照 |
| `district` | `VARCHAR(32) NOT NULL` | 区县快照 |
| `detail` | `VARCHAR(255) NOT NULL` | 详细地址快照 |
| `cancelled_at` | `DATETIME(6) NULL` | 取消时间 |
| `paid_at` | `DATETIME(6) NULL` | 支付时间 |
| `expires_at` | `DATETIME(6) NOT NULL` | 支付截止时间 |
| `carrier` | `VARCHAR(32) NULL` | 承运商 |
| `tracking_no` | `VARCHAR(64) NULL UK` | 物流单号 |
| `shipped_at` | `DATETIME(6) NULL` | 发货时间 |
| `received_at` | `DATETIME(6) NULL` | 收货时间 |
| 完整审计字段 | — | 创建、更新、版本和逻辑删除信息 |

`member_id + request_no` 唯一，防止重复下单。

示例：

```json
[
  {"id":90001,"order_no":"ORD202701020001","member_id":10001,"request_no":"web-req-001","status":"PENDING_PAYMENT","total_quantity":1,"total_amount":4999.00,"receiver_name":"小明","expires_at":"2027-01-02 10:15:00","paid_at":null},
  {"id":90002,"order_no":"ORD202701010002","member_id":10002,"request_no":"web-req-002","status":"COMPLETED","total_quantity":2,"total_amount":258.00,"receiver_name":"小红","paid_at":"2027-01-01 09:05:00","carrier":"顺丰速运","tracking_no":"SF202701010002","received_at":"2027-01-02 15:00:00"}
]
```

### 5.2 `order_item`：订单商品明细表

保存下单时的商品快照，后续商品改名或改价不会影响历史订单。

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 订单明细 ID |
| `order_id` | `BIGINT NOT NULL FK` | 关联 `order_info.id` |
| `cart_item_id` | `BIGINT NOT NULL` | 来源购物车明细 ID |
| `sku_id` | `BIGINT NOT NULL` | SKU ID |
| `spu_id` | `BIGINT NOT NULL` | SPU ID |
| `sku_no` | `VARCHAR(64) NOT NULL` | SKU 编号快照 |
| `sku_name` | `VARCHAR(1024) NOT NULL` | SKU 名称快照 |
| `specs_json` | `JSON NOT NULL` | 规格快照 |
| `image_url` | `VARCHAR(512) NULL` | 商品图片快照 |
| `unit_price` | `DECIMAL(18,2) NOT NULL` | 下单单价 |
| `quantity` | `INT NOT NULL` | 购买数量 |
| `line_total` | `DECIMAL(18,2) NOT NULL` | 明细总金额 |
| `created_at` | `DATETIME(6) NOT NULL` | 创建时间 |

示例：

```json
[
  {"id":91001,"order_id":90001,"cart_item_id":80001,"sku_id":20000,"spu_id":10000,"sku_no":"SKU20260001","sku_name":"华为 Mate 80 256GB/白色","specs_json":"{\"容量\":\"256GB\",\"颜色\":\"白色\"}","unit_price":4999.00,"quantity":1,"line_total":4999.00},
  {"id":91002,"order_id":90002,"cart_item_id":80002,"sku_id":20400,"spu_id":10040,"sku_no":"SKU20260007","sku_name":"保温杯 500ml/白色","specs_json":"{\"容量\":\"500ml\",\"颜色\":\"白色\"}","unit_price":129.00,"quantity":2,"line_total":258.00}
]
```

### 5.3 `payment_record`：支付记录表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 支付记录 ID |
| `payment_no` | `VARCHAR(40) NOT NULL UK` | 支付流水号 |
| `order_id` | `BIGINT NOT NULL UK FK` | 关联 `order_info.id` |
| `member_id` | `BIGINT NOT NULL` | 会员 ID |
| `order_no` | `VARCHAR(32) NOT NULL` | 订单号 |
| `request_no` | `VARCHAR(64) NOT NULL` | 支付请求号 |
| `amount` | `DECIMAL(18,2) NOT NULL` | 支付金额 |
| `channel` | `VARCHAR(16) NOT NULL` | 支付渠道，当前为 `SIMULATED` |
| `status` | `VARCHAR(16) NOT NULL` | 当前只保存 `SUCCESS` |
| `created_at` | `DATETIME(6) NOT NULL` | 创建时间 |

`member_id + request_no` 唯一；一笔订单只有一条支付成功记录。

示例：

```json
[
  {"id":92001,"payment_no":"PAY202701010001","order_id":90002,"member_id":10002,"order_no":"ORD202701010002","request_no":"pay-req-001","amount":258.00,"channel":"SIMULATED","status":"SUCCESS"},
  {"id":92002,"payment_no":"PAY202701020002","order_id":90003,"member_id":10001,"order_no":"ORD202701020003","request_no":"pay-req-002","amount":129.00,"channel":"SIMULATED","status":"SUCCESS"}
]
```

### 5.4 `cart_item`：购物车明细表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 购物车明细 ID |
| `member_id` | `BIGINT NOT NULL` | 会员 ID |
| `sku_id` | `BIGINT NOT NULL` | SKU ID |
| `sku_name` | `VARCHAR(1024) NOT NULL` | SKU 名称 |
| `sku_price` | `DECIMAL(18,2) NOT NULL` | 加入购物车时的商品价格 |
| `image_url` | `VARCHAR(512) NULL` | 商品图片 |
| `quantity` | `INT NOT NULL` | 数量，必须大于 0 |
| `selected` | `TINYINT NOT NULL DEFAULT 1` | 是否选中：0 否，1 是 |
| `created_at` | `DATETIME(6) NOT NULL` | 创建时间 |
| `updated_at` | `DATETIME(6) NOT NULL` | 更新时间 |
| `version` | `INT NOT NULL DEFAULT 0` | 乐观锁版本 |

`member_id + sku_id` 唯一，同一会员的同一 SKU 只占一行。

示例：

```json
[
  {"id":80001,"member_id":10001,"sku_id":20000,"sku_name":"华为 Mate 80 256GB/白色","sku_price":4999.00,"quantity":1,"selected":1},
  {"id":80002,"member_id":10001,"sku_id":20400,"sku_name":"保温杯 500ml/白色","sku_price":129.00,"quantity":2,"selected":0}
]
```

### 5.5 `after_sale`：售后申请主表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 售后单 ID |
| `after_sale_no` | `VARCHAR(40) NOT NULL UK` | 售后单号 |
| `order_id` | `BIGINT NOT NULL FK` | 关联 `order_info.id` |
| `order_no` | `VARCHAR(32) NOT NULL` | 订单号 |
| `member_id` | `BIGINT NOT NULL` | 会员 ID |
| `request_no` | `VARCHAR(64) NOT NULL` | 售后申请请求号 |
| `status` | `VARCHAR(16) NOT NULL` | `PENDING`、`APPROVED`、`REJECTED`、`COMPLETED` |
| `reason` | `VARCHAR(500) NULL` | 用户申请理由 |
| `total_quantity` | `INT NOT NULL` | 售后总数量 |
| `refund_amount` | `DECIMAL(18,2) NOT NULL` | 退款总金额 |
| `created_at` | `DATETIME(6) NOT NULL` | 创建时间 |
| `created_by` | `BIGINT NOT NULL DEFAULT 0` | 创建人 ID |
| `updated_at` | `DATETIME(6) NOT NULL` | 更新时间 |
| `updated_by` | `BIGINT NOT NULL DEFAULT 0` | 更新人 ID |
| `reviewed_at` | `DATETIME(6) NULL` | 审核时间 |
| `completed_at` | `DATETIME(6) NULL` | 完成时间 |
| `version` | `INT NOT NULL DEFAULT 0` | 乐观锁版本 |
| `deleted` | `TINYINT NOT NULL DEFAULT 0` | 逻辑删除标记 |

`member_id + request_no` 唯一，防止重复提交申请。

示例：

```json
[
  {"id":95001,"after_sale_no":"AS202701020001","order_id":90002,"order_no":"ORD202701010002","member_id":10002,"request_no":"after-req-001","status":"PENDING","reason":"商品包装破损","total_quantity":1,"refund_amount":129.00},
  {"id":95002,"after_sale_no":"AS202701010002","order_id":90003,"order_no":"ORD202701020003","member_id":10001,"request_no":"after-req-002","status":"COMPLETED","reason":"收到商品有划痕","total_quantity":1,"refund_amount":129.00,"completed_at":"2027-01-02 12:00:00"}
]
```

### 5.6 `after_sale_item`：售后商品明细表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 售后明细 ID |
| `after_sale_id` | `BIGINT NOT NULL FK` | 关联 `after_sale.id` |
| `order_item_id` | `BIGINT NOT NULL FK` | 关联 `order_item.id` |
| `sku_id` | `BIGINT NOT NULL` | SKU ID |
| `quantity` | `INT NOT NULL` | 售后数量 |
| `unit_price` | `DECIMAL(18,2) NOT NULL` | 商品单价 |
| `refund_amount` | `DECIMAL(18,2) NOT NULL` | 明细退款金额 |
| `created_at` | `DATETIME(6) NOT NULL` | 创建时间 |

`after_sale_id + order_item_id` 唯一。

示例：

```json
[
  {"id":96001,"after_sale_id":95001,"order_item_id":91002,"sku_id":20400,"quantity":1,"unit_price":129.00,"refund_amount":129.00},
  {"id":96002,"after_sale_id":95002,"order_item_id":91003,"sku_id":20410,"quantity":1,"unit_price":159.00,"refund_amount":159.00}
]
```

### 5.7 `refund_record`：退款记录表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 退款记录 ID |
| `refund_no` | `VARCHAR(40) NOT NULL UK` | 退款流水号 |
| `after_sale_id` | `BIGINT NOT NULL UK FK` | 关联 `after_sale.id` |
| `amount` | `DECIMAL(18,2) NOT NULL` | 退款金额 |
| `channel` | `VARCHAR(16) NOT NULL` | 退款渠道，当前为 `SIMULATED` |
| `status` | `VARCHAR(16) NOT NULL` | 当前只保存 `SUCCESS` |
| `created_at` | `DATETIME(6) NOT NULL` | 创建时间 |

示例：

```json
[
  {"id":97001,"refund_no":"RF202701020001","after_sale_id":95002,"amount":129.00,"channel":"SIMULATED","status":"SUCCESS"},
  {"id":97002,"refund_no":"RF202701020002","after_sale_id":95003,"amount":89.00,"channel":"SIMULATED","status":"SUCCESS"}
]
```

### 5.8 `order_inventory_recovery`：订单库存补偿表

用于订单取消、支付失败等场景下库存恢复失败后的重试和追踪。

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 补偿记录 ID |
| `order_no` | `VARCHAR(64) NOT NULL UK` | 订单号 |
| `status` | `VARCHAR(16) NOT NULL` | `IN_PROGRESS`、`PENDING`、`RETRY`、`COMPLETED` |
| `retry_count` | `INT NOT NULL DEFAULT 0` | 已重试次数 |
| `next_retry_at` | `DATETIME(6) NOT NULL` | 下次重试时间 |
| `last_error` | `VARCHAR(1000) NULL` | 最近一次错误 |
| `created_at` | `DATETIME(6) NOT NULL` | 创建时间 |
| `updated_at` | `DATETIME(6) NOT NULL` | 更新时间 |
| `version` | `INT NOT NULL DEFAULT 0` | 乐观锁版本 |

示例：

```json
[
  {"id":98001,"order_no":"ORD202701020001","status":"RETRY","retry_count":2,"next_retry_at":"2027-01-02 10:20:00","last_error":"库存服务暂时不可用","version":2},
  {"id":98002,"order_no":"ORD202701010009","status":"COMPLETED","retry_count":1,"next_retry_at":"2027-01-01 11:00:00","last_error":null,"version":2}
]
```

### 5.9 `after_sale_assistant_setting`：智能售后助手配置表

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT PK` | 配置 ID |
| `mode` | `VARCHAR(16) NOT NULL DEFAULT 'DISABLED'` | `PREVIEW`、`SINGLE_AUTO`、`ALL_AUTO`、`DISABLED` |
| `auto_approve_max_amount` | `DECIMAL(18,2) NOT NULL` | 自动通过金额上限 |
| `after_sale_max_age_days` | `INT NOT NULL` | 售后审核期限，1～30 天 |
| `auto_reject_enabled` | `TINYINT NOT NULL DEFAULT 1` | 是否允许自动拒绝 |
| `version` | `INT NOT NULL DEFAULT 0` | 乐观锁版本 |
| `updated_at` | `DATETIME(6) NOT NULL` | 更新时间 |
| `updated_by` | `BIGINT NOT NULL DEFAULT 0` | 更新人 ID |

该表按单行配置使用，实际只保留 `id = 1`。下面两条表示两个不同时刻的配置，不是同时存在两份生效配置。

示例：

```json
[
  {"id":1,"mode":"PREVIEW","auto_approve_max_amount":100.00,"after_sale_max_age_days":7,"auto_reject_enabled":1,"version":0},
  {"id":1,"mode":"SINGLE_AUTO","auto_approve_max_amount":100.00,"after_sale_max_age_days":7,"auto_reject_enabled":1,"version":1}
]
```

### 5.10 `after_sale_review_audit`：智能售后审核审计表

记录智能体初审、评审模型、规则判断、人工确认和最终执行结果。

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `BIGINT AUTO_INCREMENT PK` | 审计记录 ID |
| `review_id` | `VARCHAR(64) NOT NULL` | 一次审核流程 ID |
| `admin_id` | `BIGINT NOT NULL` | 发起审核的管理员 ID |
| `after_sale_id` | `BIGINT NOT NULL` | 售后单 ID |
| `after_sale_version` | `INT NOT NULL` | 发起审核时的售后单版本 |
| `mode` | `VARCHAR(16) NOT NULL` | 审核模式 |
| `status` | `VARCHAR(32) NOT NULL` | 例如 `ANALYZING`、`WAITING_ADMIN`、`SUCCEEDED`、`FAILED` |
| `decision` | `VARCHAR(16) NOT NULL` | `APPROVE`、`REJECT`、`MANUAL` 等 |
| `summary` | `VARCHAR(500) NOT NULL` | 审核摘要 |
| `analysis_json` | `TEXT NULL` | 初审模型结果 |
| `critic_json` | `TEXT NULL` | 评审模型结果 |
| `rules_json` | `TEXT NULL` | Java 硬规则结果 |
| `result_json` | `TEXT NULL` | 最终执行结果 |
| `message` | `VARCHAR(500) NULL` | 附加信息或错误信息 |
| `created_at` | `DATETIME(6) DEFAULT CURRENT_TIMESTAMP(6)` | 创建时间 |

按 `review_id`、`after_sale_id`、`admin_id + created_at` 建立查询索引。

示例：

```json
[
  {"id":1,"review_id":"review-20270102-001","admin_id":1,"after_sale_id":95001,"after_sale_version":0,"mode":"PREVIEW","status":"WAITING_ADMIN","decision":"MANUAL","summary":"退款金额超过自动通过上限，建议人工审核","rules_json":"{\"decision\":\"MANUAL\"}"},
  {"id":2,"review_id":"review-20270102-002","admin_id":1,"after_sale_id":95002,"after_sale_version":0,"mode":"SINGLE_AUTO","status":"SUCCEEDED","decision":"APPROVE","summary":"订单、支付、金额和数量校验通过","result_json":"{\"afterSaleStatus\":\"COMPLETED\"}"}
]
```

## 6. Flyway 迁移历史表

四个业务库各有一张由 Flyway 自动维护的 `flyway_schema_history`，用于记录 SQL 迁移是否执行成功。

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `installed_rank` | `INT PK` | 安装顺序 |
| `version` | `VARCHAR(50) NULL` | 迁移版本 |
| `description` | `VARCHAR(200) NOT NULL` | 迁移说明 |
| `type` | `VARCHAR(20) NOT NULL` | 迁移类型 |
| `script` | `VARCHAR(1000) NOT NULL` | 脚本名称 |
| `checksum` | `INT NULL` | 脚本校验和 |
| `installed_by` | `VARCHAR(100) NOT NULL` | 执行账号 |
| `installed_on` | `TIMESTAMP NOT NULL` | 执行时间 |
| `execution_time` | `INT NOT NULL` | 执行耗时，单位毫秒 |
| `success` | `BOOLEAN NOT NULL` | 是否成功 |

示例：

```json
[
  {"installed_rank":1,"version":"1","description":"create product category","type":"SQL","script":"V1__create_product_category.sql","installed_by":"smart_app","execution_time":35,"success":true},
  {"installed_rank":2,"version":"3","description":"create product brand","type":"SQL","script":"V3__create_product_brand.sql","installed_by":"smart_app","execution_time":28,"success":true}
]
```

## 7. 核心表关系

```text
product_category ──< product_spu >── product_brand
product_spu ──< product_sku ──< product_sku_spec

sys_user ──< sys_user_role >── sys_role ──< sys_role_permission >── sys_permission
member_user ──< member_address

warehouse ──< inventory_stock
warehouse ──< inventory_flow

order_info ──< order_item
order_info ── payment_record
order_info ──< after_sale ──< after_sale_item >── order_item
after_sale ── refund_record
after_sale ──< after_sale_review_audit
```

其中 `──<` 表示一对多，`──` 表示当前业务约束下的一对一关系。

## 8. 设计要点

- **按服务拆库**：商品、用户、库存和订单分别由对应服务维护，减少服务之间的数据库耦合。
- **历史快照**：订单保存商品、价格、规格和地址快照，避免后续资料修改影响历史交易。
- **幂等控制**：订单、支付、售后和库存流水通过业务请求号唯一约束防止重复处理。
- **并发控制**：核心记录使用 `version` 乐观锁，库存通过数据库原子更新与流水共同保证一致性。
- **故障补偿**：商品 Outbox 和订单库存补偿表记录待处理状态，支持失败重试和事后追踪。
- **AI 审计**：智能售后同时保存模型分析、评审结果、Java 规则结果和最终执行结果，便于复核。
- **可维护性**：表结构通过 Flyway 版本化迁移，避免手工修改环境造成结构不一致。
