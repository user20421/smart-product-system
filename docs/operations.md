# 运维与故障恢复指南

[返回项目总览](../README.md)

本文面向开发和运维人员，说明健康检查、备份、故障恢复和 MySQL 人工切换。执行破坏性演练前先确认项目、容器名和数据卷，保留命令输出与业务日志。

## 健康检查与告警

```bash
python deploy/ops/health_check.py --apps
```

检查 MySQL 主从、Redis、RabbitMQ、Elasticsearch、Nacos，以及六个 Java 服务和 Python 智能体服务。全容器部署设置：

```bash
OPS_APP_CHECK_MODE=container python deploy/ops/health_check.py --apps
```

检查项包括：

- Redis 内存和 `noeviction` 策略。
- MySQL 复制线程与延迟。
- 商品 Outbox 积压、等待时间和保留清理。
- 订单库存恢复与售后恢复超期记录。
- RabbitMQ 主队列和死信队列积压。
- Elasticsearch 集群和商品索引。
- Nacos 配置中心与业务服务健康状态。

退出码为 `0`（无告警）、`1`（有警告）、`2`（有失败）。阈值通过 `OPS_REDIS_MEMORY_WARN_RATIO`、`OPS_REPLICA_LAG_WARN_SECONDS`、`OPS_OUTBOX_WARN`、`OPS_OUTBOX_AGE_WARN_SECONDS`、`OPS_RABBITMQ_BACKLOG_WARN` 调整，可接入现有定时告警。

## 维护模式

```bash
python deploy/nacos/set_maintenance.py enable
python deploy/nacos/set_maintenance.py disable
```

维护模式通过 Nacos 修改 Gateway 的 `maintenance.enabled`。开启后业务请求返回 `503 SYSTEM_MAINTENANCE`，健康检查仍可访问。生产脚本需要 `NACOS_SERVER_ADDR`、`NACOS_NAMESPACE`、`NACOS_USERNAME`、`NACOS_PASSWORD`。

只有恢复验证完成后才能关闭维护模式；失败时保持维护状态并转入人工处理。

## MySQL 备份与恢复验证

```bash
python deploy/mysql/backup.py create
python deploy/mysql/backup.py create --verify
python deploy/mysql/backup.py verify
python deploy/mysql/backup.py verify --file <备份文件>
```

- 使用一致性快照导出四个业务库并直接压缩为 `.sql.gz`。
- 默认保留最近 7 份，仅在新备份成功后轮换旧文件；`BACKUP_RETENTION_COUNT` 可调整。
- `--verify` 创建无宿主机端口、无持久卷的临时空 MySQL，导入备份并逐表比对记录数，结束后删除临时容器。
- 恢复对账在无业务写入的维护窗口执行，避免备份后的正常写入造成计数差异。
- 备份不包含 MySQL 系统库账号，正式恢复后需重建业务、只读和复制账号及权限。

建议每日创建备份，每周在维护窗口执行一次恢复验证，并定期将备份复制到独立存储位置。

## 图片备份与恢复校验

```bash
python deploy/storage/backup.py create --verify
python deploy/storage/backup.py verify
```

备份脚本读取宿主机图片目录，通过 `STORAGE_LOCAL_DIR` 指定；生产容器部署时传入 `LOCAL_STORAGE_DIR` 的宿主机值，而不是容器内 `/app/storage`：

```bash
STORAGE_LOCAL_DIR=/var/lib/smart-product/storage python deploy/storage/backup.py create --verify
```

备份包含逐文件 SHA256 清单，验证时执行真实解包和内容比对。默认保留最近 7 份，可通过 `STORAGE_BACKUP_DIR` 和 `STORAGE_BACKUP_RETENTION_COUNT` 调整。

## MySQL 主从检查

主库负责全部写入和强一致查询，从库只承担允许延迟的商品查询。主库 ROW binlog 同步到从库，两台实例 binlog 默认保留 7 天。

```bash
docker exec smart-product-mysql-replica mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "SHOW REPLICA STATUS\G"
```

要求 `Replica_IO_Running=Yes`、`Replica_SQL_Running=Yes`，`Last_IO_Error` 和 `Last_SQL_Error` 为空，延迟处于可接受范围。从库启用 `read_only` 和 `super_read_only`。

停止从库后，商品公开 MySQL 查询应回退主库；恢复后日志出现 `replica recovered`。可通过以下接口验证：

```bash
curl -fsS "http://127.0.0.1:8080/api/open/products/search?keyword=%E5%8D%8E%E4%B8%BA&pageNum=1&pageSize=3"
curl -fsS "http://127.0.0.1:8080/api/open/categories/tree"
curl -fsS "http://127.0.0.1:8080/api/open/brands"
```

## Redis 故障

当前固定单 Redis、`64MB`、`noeviction`，AOF 开启且 `appendfsync=everysec`，RDB 使用默认规则，所有 key 均有 TTL。

- 会话丢失允许重新登录；连接异常时认证失败关闭并返回 `503`。
- 公共缓存与抢购查询回源 MySQL，并限制回源并发。
- 缓存重建锁丢失后，另一客户端可获得锁；数据库事务、唯一约束和幂等防止重复业务写入。
- Redisson 续期失败不会自动中断业务方法，最终正确性仍由数据库约束保证。
- 内存满时新写入可能失败，缓存回源，登录等受保护操作明确报错；重点监控内存和拒绝写入日志。

恢复后检查缓存失效重试、会话、Outbox 和定时任务。AI 操作预览丢失后必须重新生成，不得直接执行旧写操作。

## RabbitMQ 故障

商品和订单消息使用持久化投递、持久交换机与队列、发布确认和路由返回。消费者完成业务处理后才确认消息。

- Broker 暂不可用：商品 Outbox 保持 `PENDING` 或 `RETRY`，恢复后自动发布。
- 订单超时消息失败：重建拓扑并重试一次，仍失败由数据库扫描取消。
- 队列、交换机或 Broker 数据丢失：恢复 RabbitMQ，再调用商品全量重建接口；订单和支付由数据库扫描兜底。
- 消费重复：依靠事件消费标记、订单状态 CAS、库存流水和数据库唯一约束保持幂等。
- 死信：结合事件 ID、商品 ID 和 Outbox 排查，排除故障后通过全量重建生成新事件，不反复投递毒消息。

商品全量重建：

```text
POST /api/admin/products/reindex
```

该路由超时为 300 秒。已有旧版 `product.search.queue` 缺少死信参数时，先确认消息已经消费或补偿，再执行：

```bash
bash deploy/rabbitmq/configure-product-search.sh
```

脚本只删除消息数为 0 的旧队列，有消息时拒绝操作。随后重启商品服务或调用重建接口。

## Elasticsearch 故障

MySQL 商品数据为权威来源。ES 不可用时商品修改仍先提交 MySQL，ES 搜索明确返回 `503`，失败事件经重试后进入死信队列。

恢复步骤：

1. 恢复 Elasticsearch 并确认集群健康。
2. 检查 RabbitMQ 消费、死信和 Outbox 状态。
3. 调用商品全量重建接口，从 MySQL 生成最新事件。
4. 等待队列消费完成，对比 MySQL 上架商品数与 ES 文档数。
5. 确认旧事件未覆盖新数据，再处理已确认恢复的死信记录。

单节点商品索引固定 1 个主分片、0 个副本。

## 受保护的本地故障演练

```bash
python deploy/ops/fault_drill.py redis
python deploy/ops/fault_drill.py rabbitmq
python deploy/ops/fault_drill.py elasticsearch
```

以上命令只展示计划。添加 `--execute` 才会停止目标容器：

```bash
python deploy/ops/fault_drill.py redis --execute
```

脚本检查 MySQL、七个应用和数据基线，RabbitMQ 有未处理消息时拒绝演练；随后开启维护模式、停止并恢复目标、核对业务数据。恢复成功才关闭维护模式，失败时保持维护状态。

演练脚本面向本地开发环境。生产鉴权环境按照本文手动步骤执行，并提前确认维护窗口和回退方案。

## MySQL 主库人工切换

固定两台 MySQL，主库严重故障由开发和运维协作处理，不引入自动选举。

1. **记录与停写**：保存故障时间、主从 binlog 位点、复制错误和业务日志，开启维护模式，停止各业务写入入口。
2. **核对位点**：主库可访问时执行 `SHOW BINARY LOG STATUS`，与从库 `Relay_Source_Log_File`、`Exec_Source_Log_Pos` 对照。只有确认从库已应用全部已提交数据后才能提升；无法追平时先评估缺失 binlog。
3. **提升从库**：

   ```bash
   docker exec smart-product-mysql-replica mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "STOP REPLICA; SET GLOBAL super_read_only=OFF; SET GLOBAL read_only=OFF;"
   ```

4. **切换应用**：将各服务 `MYSQL_HOST`、`MYSQL_PORT` 指向新主库，核验账号权限后重启。旧主库不得继续接收写入。
5. **重建旧主库**：原主库修复后，以新主库备份重新建立从库，不能直接恢复旧复制链路。新从库使用备份位点执行 `CHANGE REPLICATION SOURCE TO`，需要时保留 `GET_SOURCE_PUBLIC_KEY=1`。
6. **恢复读扩展**：将商品服务 `MYSQL_REPLICA_HOST` 指向新从库；没有可用从库前设置 `MYSQL_REPLICA_ENABLED=false`。
7. **业务验收**：复核搜索、下单、支付、取消、退款和库存对账，确认健康后关闭维护模式。

运维负责位点、备份和切换执行，开发负责业务对账与补偿。任何不一致都必须保留记录并完成补偿后才能恢复访问。

## 智能售后审计与恢复

每次审核在订单库 `after_sale_review_audit` 追加保存审核 ID、售后 ID、管理员、状态、决定、总结、执行消息和时间。可在管理后台审核抽屉查看时间线，或替换审核 ID 查询：

```bash
docker exec smart-product-mysql mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "SELECT review_id, after_sale_id, admin_id, status, decision, summary, message, created_at FROM smart_product_order.after_sale_review_audit WHERE review_id='替换为审核ID' ORDER BY id;"
```

`EXECUTING` 超过配置时间后，Python 启动恢复或管理员刷新时执行只读复核：未发起执行则结束预览；已发起但结果不明时保持 `UNKNOWN`，不自动重放审批。已变成 `APPROVED` 的售后由订单服务现有恢复任务完成退款与库存回补。

Redis 审核预览默认保留 30 分钟，MySQL 审计长期保留。处理未知结果时先核对售后状态、退款记录、库存流水和审计，再决定人工补偿；不要重复点击或重新发起自动审批来代替对账。模型异常、额度不足或评审不通过只影响智能预审，传统人工售后审核仍可使用。

`PREVIEW` 和 `ALL_AUTO` 会启动后台领取，默认每 30 秒最多领取 2 笔，每日最多领取 100 笔；切换 `SINGLE_AUTO` 或 `DISABLED` 后停止领取新任务。自动待审查询会排除已有自动模式审计的申请。调整模式前应观察当前执行状态，停用不会盲目中断已发起的写操作，结果仍按只读复核和恢复流程处理。

管理页状态区域展示待审核数量、今日自动处理结果、任务额度和模型输入/输出 Token。每日统计按 `Asia/Shanghai` 日期计算；模型用量保存于 Redis，属于运维观测数据，不作为业务事实来源。
