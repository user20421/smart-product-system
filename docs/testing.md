# 测试与压测指南

[返回项目总览](../README.md)

本文说明后端、前端、测试数据、性能基准和已有验收记录。历史数据用于相同环境下的对比，不构成生产容量承诺。

## 后端完整验证

先启动开发基础设施：

```powershell
docker compose up -d
python deploy/mysql/configure_replica.py
```

共享资源模式：

```powershell
./mvnw.cmd clean verify
```

Windows 上默认商品搜索为 Elasticsearch，无需额外切换。需要显式指定时，在 Git Bash 中执行：

```bash
SEARCH_BACKEND=elasticsearch ./mvnw clean verify
```

完全隔离的 Testcontainers 模式：

```bash
TEST_RESOURCE_MODE=testcontainers SEARCH_BACKEND=elasticsearch ./mvnw clean verify
```

隔离模式需要 Docker 正常运行，测试结束后自动删除临时容器。共享模式为每个测试类创建独立数据库、账号、Redis 前缀、RabbitMQ Virtual Host、ES 索引和 Nacos 配置组。

## 单模块与专项测试

```powershell
./mvnw.cmd -pl catalog-service -am test
./mvnw.cmd -pl user-service -am test
./mvnw.cmd -pl inventory-service -am test
./mvnw.cmd -pl order-service -am test
./mvnw.cmd -pl gateway -am test
./mvnw.cmd -pl ai-service -am test
```

指定测试类：

```bash
./mvnw -pl catalog-service -am -Dtest=CatalogSearchIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test
./mvnw -pl catalog-service -am -Dtest=PromotionIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test
```

指定单个方法时，在 `-Dtest` 的类名后添加 `#方法名`。

ES 未启用时跳过 ES 与 MQ 联动测试，MySQL 搜索测试始终运行。MinIO 实际上传测试在共享模式下需要显式执行 `docker compose --profile minio up -d minio` 并设置 `STORAGE_ENABLED=true`；普通 Spring 测试不依赖 MinIO。

测试资源细节见 [common-test](../smart-product-common/common-test/README.md)。

Python 智能体连通性测试需要先启动 `../smart-product-python` 和 Nacos，再显式执行 `AGENT_SMOKE_ENABLED=true ./mvnw -pl ai-service -am -Dtest=AgentClientIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`。该测试验证 Java 通过 Nacos 服务名调用 FastAPI，未启用环境变量时自动跳过。

Java MCP Tool 实验使用 `MCP_SERVER_ENABLED=true` 启动 AI 服务，然后在 Python 环境执行 `python scripts/mcp_echo_client.py`。客户端通过 SSE 完成工具发现和 `agentEcho` 调用，默认关闭 MCP Server，不影响日常测试。

运营巡检的真实集成测试需要先启动 Python、Nacos 及全部业务服务，再执行 `AGENT_SMOKE_ENABLED=true ./mvnw -pl ai-service -am -Dtest=AgentInspectionClientIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`。该测试验证管理员巡检报告、三个只读 MCP 工具及最近报告契约，未启用环境变量时自动跳过。

主动巡检验证使用短周期临时 Python 实例，设置 `INSPECTION_SCHEDULE_INITIAL_DELAY_SECONDS=1`、`INSPECTION_SCHEDULE_INTERVAL_SECONDS=2`、`NACOS_DISCOVERY_ENABLED=false`，确认日志出现 `Scheduled inspection completed` 后停止临时实例。模型摘要验证手动执行与连续读取，要求摘要事实校验通过且后续读取不重复调用模型。

索引动作真实验收需要启动带 `MCP_SERVER_ENABLED=true` 的 AI 服务、商品服务、Python、Gateway 和基础设施。先保存并删除一条 ES 文档制造可恢复差异，验证取消不重建，再预览并确认执行；结果未知时只读刷新，直到 MySQL 与 ES 数量一致且 Outbox 和消费队列追平。最后验证重复确认不重复执行并恢复测试文档。全量商品事件可能需要数分钟，不应以短时间等待代替最终对账。

## 前端验证

在 `../smart-product-ui` 执行：

```powershell
npm ci
npm run build
npm run test:e2e
```

Playwright 使用本机 Chrome/Chromium，自动启动或复用 `127.0.0.1:5173` 的 Vite 服务。运行端到端测试前需要后端 Gateway 和业务服务可用。

当前 38 项浏览器测试覆盖商城、会员与后台导航、身份权限、分页、订单履约售后、限时抢购、会员 AI、运营巡检、索引动作恢复和审计。

## 开发测试数据

`deploy/dev-data/rebuild.py` 使用 Docker 中的 MySQL 和 Python 标准库生成关联完整的数据，默认包括：

- 12000 个商品及 SKU。
- 100 个会员。
- 20000 笔订单、18000 笔支付。
- 2000 条售后和 52668 条库存流水。

```powershell
python deploy/dev-data/rebuild.py backup
python deploy/dev-data/rebuild.py rebuild
python deploy/dev-data/rebuild.py verify
python deploy/dev-data/rebuild.py cleanup
```

重建前自动备份四个业务库到 `deploy/dev-data/backups`。脚本只清理和重建 `DEV-` 前缀及保留 ID 段数据，不清空其他账号和业务数据。开发会员为 `dev_member_001` 至 `dev_member_100`，密码统一为 `Admin@123456`，仅用于本地测试。`seed` 跳过备份，仅用于已有备份后的快速重建。

可通过 `--products`、`--orders`、`--members` 调整规模，脚本内置上限避免本机数据量失控。`verify` 校验数量、孤儿记录、负库存和库存流水，对账异常应先处理再压测。

## 分页验证

- 商城 `GET /api/open/products/search` 和会员订单 `GET /api/orders` 使用页码分页，返回总数和页码信息。
- `/api/open/products/search/cursor` 与 `/api/orders/cursor` 使用稳定排序游标，ES 使用 `search_after`。
- 公开页码接口最多访问 10000 条结果，后台最多 100000 条，超出返回 `PAGE_TOO_DEEP`。
- MySQL 商品、订单、售后和库存分页使用延迟关联，避免深页读取大量宽行。

验收需要覆盖指定页、深页、连续翻页无重复、错误游标和过深页码拒绝，并用 `EXPLAIN` 核对分页索引。

## 压测基准

日常固定使用 `GET /api/open/products/search/cursor?pageSize=10`：

- 10 个虚拟用户各请求 20 次热身。
- 40 个虚拟用户各请求 50 次，即 2000 次请求/轮。
- 连续三轮，记录吞吐量、平均响应、P95、错误率和本机负载。

```powershell
python deploy/load/load_test.py cursor --rounds 3
```

其他场景：

```powershell
python deploy/load/load_test.py smoke
python deploy/load/load_test.py baseline
python deploy/load/load_test.py sentinel
python deploy/load/load_test.py cleanup
```

压测使用独立商品、库存和临时会员，结束后自动清理。Sentinel 场景需要启动 Dashboard，并为 Gateway 和订单服务设置 `SENTINEL_ENABLED=true`。

更高档位仅用于探索瓶颈；错误率超过 1%、P95 超过 3000ms 或本机明显卡顿时停止升档。

## 历史基准与验收记录

### 2026-12-30 分档测试

| 虚拟用户/请求数 | 吞吐量 |
| --- | --- |
| 20 / 1000 | 380.68 req/s |
| 30 / 1500 | 419.77 req/s |
| 50 / 2500 | 672.85 req/s |
| 80 / 4000 | 622.51 req/s |
| 100 / 5000 | 800.14 req/s |
| 150 / 7500 | 807.41 req/s |

各档错误率均为 0%。150 用户平均响应 175.04ms、P95 203.81ms，已出现吞吐平台和延迟增长。后续相同 40 用户三轮吞吐量为 889.22、912.83、882.92 req/s，P95 为 49.68、50.26、57.93ms，因此固定为日常基准。

### 2026-12-31 最终优化后

- MySQL 主从只读路径三轮吞吐量：252.36、307.98、315.18 req/s；P95：211.38、145.34、142.37ms。
- 默认 ES 路径三轮吞吐量：570.96、888.39、983.63 req/s；P95：108.12、66.31、57.86ms。
- 每轮均为 2000 请求，错误率 0%，检查成功率 100%。MySQL 与 ES 路径工作负载不同，不直接等价比较。

### 已完成验收

- 后端共享环境和 Testcontainers 隔离环境的完整 `clean verify` 均通过。
- 前端 38 项浏览器测试通过。
- Redis、RabbitMQ、Elasticsearch 和 MySQL 故障专项完成，覆盖恢复、补偿和业务对账。
- 商品全量重建 12030 个事件通过，最终开发数据对账为 12000 个商品、20000 笔订单和 52668 条库存流水，无孤儿记录、负库存或库存不匹配。
- 运营巡检索引动作已实测：匿名 `401`、会员 `403`，取消不执行；删除单条 ES 文档后通过完整管理链路重建，184.5 秒完成复检，MySQL/ES 均为 10826、Outbox 为 0，重复确认保持成功且不重复执行。缺失文档的外部版本冲突恢复另有单元测试和真实 ES 集成测试。
- 收尾专项覆盖同数量但名称错误、ES 毫秒精度、缺失字段 MCP Schema、Python 进程重启恢复、Redis 停止时快速 503 与恢复、审计时间线和 MCP 会话复用。完整验收生成 12030 条事件并写入完整 MySQL 审计，随后已清理测试事件和审计数据。
- Nacos 3.0.3 连续观察 1800 秒，除两次主动配置变更外无额外重复配置推送。
- 生产 Profile、Nacos 鉴权、数据库初始化、主从复制、全部容器启动和空实例备份恢复已实测。
- 最终验证备份大小 402542 字节，SHA256 为 `6b81b2eb2afd7d9fb9ae187b7e714ac09bf2514b261ee074762749cfbd9499b2`；空实例恢复后四个业务库 28 张表记录数一致。

故障恢复操作见 [运维指南](operations.md)，生产验收命令见 [部署指南](deployment.md)。
