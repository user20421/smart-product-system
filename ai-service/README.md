# ai-service

[返回项目总览](../README.md)

AI 扩展服务提供会员闲聊、商品与订单辅助查询，以及经过明确确认的加购操作。核心商城和交易流程不依赖该服务。

- 默认地址：`127.0.0.1:8088`
- 数据存储：Redis，无独立 MySQL 数据库
- 依赖：OpenAI 兼容模型接口、Redis、Nacos
- 启动类：`com.smart.ai.AiServiceApplication`

## 能力边界

- 商品列表、关键词搜索和商品详情。
- 最近订单摘要，完整订单进入传统订单页面。
- 加购预览、确认和取消。
- 普通闲聊及不支持操作的页面指引。

支付、取消订单、售后、地址修改、购物车数量修改和后台操作由 `GuideService` 返回固定文案与白名单页面路径，不交给模型执行。

## 接口

| 接口 | 用途 |
| --- | --- |
| `POST /api/member/ai/chat` | 会员对话和模型意图分类 |
| `DELETE /api/member/ai/conversations/{conversationId}` | 清理会话上下文并取消待确认操作 |
| `GET /api/member/ai/actions/current?conversationId=...` | 恢复当前操作卡片 |
| `POST /api/member/ai/actions/{actionId}/confirm` | 确认执行待处理加购操作 |
| `POST /api/member/ai/actions/{actionId}/refresh` | 对账并刷新结果未知的操作 |
| `POST /api/member/ai/actions/{actionId}/cancel` | 取消待处理操作 |

服务通过 [catalog-api](../catalog-api/README.md) 查询商品和活动，通过 `OrderClient`、`OrderCartClient` 调用 `order-service` 的受保护内部接口。

## 意图处理

所有用户消息统一由模型分类为 `IntentResponse` JSON，不再使用快速字符串匹配决定业务意图。

- `IntentValidator` 校验 `count`、意图、参数和回答的结构。
- `BusinessIntentService` 及各业务方法校验参数白名单、类型、范围和业务唯一性。
- 多意图要求用户拆分；无效 JSON 或参数不会调用传统业务接口。
- 商品与订单事实由传统接口返回并由 Java 格式化，模型不生成价格、库存或订单状态。
- 商品列表、搜索和订单摘要最多展示 5 条；总数大于展示数时提供传统页面入口。

## 两阶段加购与状态恢复

1. **预览**：保存商品、SKU、数量、价格快照、会员、会话、过期时间和 `PENDING` 状态，不写购物车。
2. **确认或取消**：前端只提交操作 ID 和会话 ID。确认时重新校验归属、状态、商品版本、SKU 和价格，再调用传统 `addItemOnce`；取消不写购物车。

待确认操作使用 Redis Hash 与 Lua CAS 完成状态流转，重复确认不会重复执行。当前会话可通过 `current` 接口恢复操作卡片。

加购调用异常后先查询购物车对账：

- SKU 已存在：返回成功并说明未重复添加。
- SKU 明确不存在：返回失败并要求重新生成预览。
- 对账仍失败：标记 `UNKNOWN`，通过 `refresh` 或购物车页面核对，不自动重放写请求。

终态及结果未知记录保留 1 小时。对话历史和指代上下文使用 30 分钟 TTL；Redis 故障导致预览丢失后必须重新生成，不直接执行写操作。

## 模型故障降级

- `AiModelException` 区分额度耗尽、请求限流和普通模型异常，日志只记录错误类型与异常类名。
- 额度耗尽和限流不自动重复调用模型，`ChatService` 返回 `AI_UNAVAILABLE` 及对应提示。
- 前端统一提供商城和订单入口，HTTP 请求失败也使用降级界面。
- 已生成的加购预览仍可确认、取消或刷新结果，这些操作不依赖模型。

## Python 智能体扩展

`AgentClient` 通过 Nacos 服务名 `agent-service` 调用同级目录 `../smart-product-python` 的 FastAPI 服务。当前用于运营巡检、摘要和受控索引动作，不接入现有会员聊天或交易流程。

Python 服务与 Nacos 启动后，可在 Git Bash 显式执行真实连通性测试：

```bash
AGENT_SMOKE_ENABLED=true ./mvnw -pl ai-service -am -Dtest=AgentClientIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test
```

未启用该环境变量时测试自动跳过。完整 Python 环境、模型测试和启动方式见 `../smart-product-python/README.md`。

## Java MCP Tool 实验

`AgentMcpTools.agentEcho` 使用专用 `@McpTool` 和 `@McpToolParam` 发布为 MCP Tool，由注解扫描自动注册，使用 WebMvc SSE 传输，返回 `echo` 和 `source=java-mcp`。工具启用了输出 Schema，并标记为只读和封闭业务域。该实验不调用模型，也不修改业务数据。

MCP Server 默认关闭，仅在本地实验启动时开启：

```bash
MCP_SERVER_ENABLED=true java -jar ai-service/target/ai-service-0.0.1-SNAPSHOT.jar
```

客户端入口为 `http://127.0.0.1:8088/mcp/sse`，消息入口为 `/mcp/message`。`McpSecurityFilter` 校验内部服务凭证；生产环境仍应只开放内网并替换默认凭证。Python 客户端验证见 `../smart-product-python/scripts/mcp_echo_client.py`。

## 运营巡检助手

`inspection` 包提供三个只读 MCP 工具和一个受控重建工具，统一由管理员服务调用，不经过模型：

- `inventoryRisks`：调用库存服务计算近 7 天消耗与可售天数。
- `afterSaleBacklog`：调用订单服务获取售后积压与等待时间。
- `searchConsistency`：调用商品服务对比 MySQL 与 ES 数量、Outbox 状态及最近 5 个上架商品的内容和更新时间。
- `reindexProducts`：通过 `CatalogMaintenanceClient` 复用商品服务全量重建逻辑，标记为非只读、幂等和封闭业务域。

管理端只读接口为 `POST /api/admin/inspections/run` 和 `GET /api/admin/inspections/latest`，通过 `AgentInspectionClient` 调用 Python 对应接口并传递 `X-Admin-Id`。索引动作使用 `/api/admin/inspections/actions/reindex/prepare`、`/{actionId}/confirm`、`/{actionId}/cancel` 和 `GET /{actionId}`，由 `AgentInspectionActionClient` 转发；`GET /current` 恢复未完结操作，`GET /{actionId}/audit` 查询持久化审计。Gateway 要求 `inspection:view` 或 `inspection:manage` 权限，管理员通配权限可直接通过。

`InternalInspectionAuditController` 接收 Python 的内部审计请求，并通过 `CatalogMaintenanceClient` 追加到商品库。管理动作记录执行开始时间、是否已发起执行和工具结果；Python 中断恢复只读对账，不自动重放。

`McpSecurityFilter` 在 MCP 开启时保护 `/mcp/sse` 和 `/mcp/message`，校验 `X-Internal-Token`。Python 巡检报告与 Java `InspectionReport` 契约一致，最近报告由 Python 保存到 Redis，并包含按需生成且缓存的 `summary` 字段。定时巡检不调用模型，只有管理员执行或查看报告时才生成摘要，模型异常使用固定模板。

显式集成测试：`AGENT_SMOKE_ENABLED=true ./mvnw -pl ai-service -am -Dtest=AgentInspectionClientIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`。

## 主要配置

- `ALIYUN_API_KEY`
- `OPENAI_BASE_URL`、`OPENAI_MODEL`，默认模型为阿里云百炼 `qwen4-max`
- `REDIS_HOST`、`REDIS_PORT`、`REDIS_PASSWORD`
- `AI_CHAT_KEY_PREFIX`
- `INTERNAL_SERVICE_TOKEN`
- `NACOS_SERVER_ADDR`、`NACOS_NAMESPACE`、`NACOS_USERNAME`、`NACOS_PASSWORD`

模型地址、名称和对话参数见 [application.yml](src/main/resources/application.yml) 与 Nacos 配置。API Key 只通过环境变量提供。

## 构建与测试

```powershell
./mvnw.cmd -pl ai-service -am -DskipTests package
./mvnw.cmd -pl ai-service -am test
java -jar ai-service/target/ai-service-0.0.1-SNAPSHOT.jar
```

测试覆盖模型 JSON 分类、参数校验、页面指引、限量展示、会话记忆、两阶段确认、并发与重复执行、超时对账、结果恢复及 Redis 状态流转。前端另有会员 AI 浏览器测试。
