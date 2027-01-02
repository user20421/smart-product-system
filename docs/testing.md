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

智能售后真实验收需要启动基础设施、六个 Java 服务及 Python，并以 `MCP_SERVER_ENABLED=true` 启动 AI 服务。在 `../smart-product-python` 执行：

```bash
conda run --no-capture-output -n smart-product-python python scripts/after_sale_assistant_smoke.py all
```

脚本真实调用 `qwen4-max` 和完整管理链路，顺序验证 `PREVIEW` 预审后管理员同意、`ALL_AUTO` 自动通过、`SINGLE_AUTO` 自动拒绝、高额转人工、证据不足转人工及停用模式。每个场景创建隔离会员、订单、支付、售后和库存扣减流水，验证退款、回补与审计后清理测试数据。确保模型额度可用，不把模型调用纳入常规单元测试或压力测试。运行脚本时将 Python 实例设为 `AFTER_SALE_AUTO_SCHEDULER_ENABLED=false`，避免后台任务抢占隔离场景；后台领取、限额和停用由确定性调度测试覆盖。

中断恢复验收应在执行结果未知时重启 Python，确认只读复核不重复审批；已有 `APPROVED` 售后由订单服务现有恢复任务完成退款与库存回补。模型故障、评审三轮不通过、重复确认和取消另有确定性场景验证。

后台完整链路验收执行 `... after_sale_assistant_smoke.py scheduler-offline`：模型使用固定离线结果，但申请资料、Java 待审查询、MCP、Redis 状态、统计与清理均真实执行，不消耗模型 Token。模型用量采集通过伪响应回调、真实 Redis 读写和一次真实模型审核验证，状态接口能返回实际输入/输出 Token。

## 前端验证

在 `../smart-product-ui` 执行：

```powershell
npm ci
npm run build
npm run test:e2e
```

Playwright 使用本机 Chrome/Chromium，自动启动或复用 `127.0.0.1:5173` 的 Vite 服务。运行端到端测试前需要后端 Gateway 和业务服务可用。

浏览器测试覆盖商城、会员与后台导航、身份权限、分页、订单履约售后、限时抢购、会员 AI，以及智能售后预审确认、自动拒绝、人工兜底、模式切换、未知结果复核和审计。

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
- 前端 38 项浏览器测试通过，其中智能售后 9 项；Java 契约测试覆盖 `rules` 字段，浏览器测试覆盖四种模式、中文规则、运行状态、模型用量、状态失败自动重试和辅助映射缺失时的安全渲染。
- Redis、RabbitMQ、Elasticsearch 和 MySQL 故障专项完成，覆盖恢复、补偿和业务对账。
- 商品全量重建 12030 个事件通过，最终开发数据对账为 12000 个商品、20000 笔订单和 52668 条库存流水，无孤儿记录、负库存或库存不匹配。
- 智能售后已实测预审后管理员同意、自动通过、明确违规自动拒绝、高额与证据不足转人工、停用模式不调用模型；退款、库存回补和审计均完成真实对账。
- 智能售后已验证 Python 重启恢复：已有 `APPROVED` 售后不重复审批，现有恢复任务完成退款和库存回补，审计记录 `UNKNOWN → UNKNOWN → SUCCEEDED`。
- 四种模式与固定风险代码已通过真实模型场景；`preview-to-all` 复用相同审核 ID 和创建时间并直接完成执行，Redis 每日限额和真实 MCP 待审查询均已验证。
- Python 已在临时 Nacos 3.0.3 鉴权实例上完成真实登录、配置读取、服务注册、心跳和注销；生产必需配置缺失时会拒绝启动。发布脚本也在鉴权环境下成功创建命名空间并发布全部配置。
- 隔离生产 Profile 验收已通过：全新空库创建管理员并登录、AI 使用非默认内部凭证调用订单、AI 调 Python、Python 通过 MCP 调 Java 和状态统计均成功；临时资源已清理。
- 商品缺失文档的外部版本冲突恢复有单元测试和真实 ES 集成测试；旧巡检功能及其审计表已移除。
- Nacos 3.0.3 连续观察 1800 秒，除两次主动配置变更外无额外重复配置推送。
- 生产 Profile、Nacos 鉴权、数据库初始化、主从复制、全部容器启动和空实例备份恢复已实测。
- 最终验证备份大小 402542 字节，SHA256 为 `6b81b2eb2afd7d9fb9ae187b7e714ac09bf2514b261ee074762749cfbd9499b2`；空实例恢复后四个业务库 28 张表记录数一致。

故障恢复操作见 [运维指南](operations.md)，生产验收命令见 [部署指南](deployment.md)。
