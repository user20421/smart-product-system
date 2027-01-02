# ai-service

[返回项目总览](../README.md)

AI 扩展服务提供会员对话与受控加购、智能售后管理入口及 Java MCP 工具。核心商城和交易流程不依赖该服务。

- 默认地址：`127.0.0.1:8088`
- 数据存储：Redis，无独立 MySQL 数据库
- 依赖：OpenAI 兼容模型接口、Redis、Nacos、`order-service`、`agent-service`
- 启动类：`com.smart.ai.AiServiceApplication`

## 会员 AI 能力边界

- 商品列表、关键词搜索和商品详情。
- 最近订单摘要，完整订单进入传统订单页面。
- 加购预览、确认和取消。
- 普通闲聊及不支持操作的页面指引。

支付、取消订单、售后、地址修改、购物车数量修改等操作由 `GuideService` 返回固定文案与白名单页面路径，不交给模型执行。

| 接口 | 用途 |
| --- | --- |
| `POST /api/member/ai/chat` | 会员对话和模型意图分类 |
| `DELETE /api/member/ai/conversations/{conversationId}` | 清理会话上下文并取消待确认操作 |
| `GET /api/member/ai/actions/current?conversationId=...` | 恢复当前操作卡片 |
| `POST /api/member/ai/actions/{actionId}/confirm` | 确认执行待处理加购操作 |
| `POST /api/member/ai/actions/{actionId}/refresh` | 对账并刷新结果未知的操作 |
| `POST /api/member/ai/actions/{actionId}/cancel` | 取消待处理操作 |

所有用户消息统一由模型分类为 `IntentResponse` JSON。`IntentValidator` 和业务服务校验结构、参数白名单、类型、范围及业务唯一性；无效 JSON 或参数不会调用传统业务接口。商品和订单事实由传统接口返回并由 Java 格式化，列表与摘要最多展示 5 条。

加购采用预览、确认两阶段操作。确认时重新校验归属、商品版本、SKU 和价格，再复用传统 `addItemOnce`；取消不写购物车。Redis Hash 与 Lua CAS 防止重复执行，调用异常先查询购物车对账，结果未知时不自动重放。

模型额度耗尽、限流和普通异常均有明确降级响应，不自动重复调用模型。已生成的加购预览仍可确认、取消或刷新结果。

## 智能售后助手

`aftersale` 包是管理端适配层和 MCP 工具层，LangGraph 初审、评审与状态编排位于同级 `../smart-product-python`。Java 负责管理员鉴权后的身份传递、真实业务资料聚合、最终规则与执行权限。

管理接口：

| 接口 | 用途 |
| --- | --- |
| `GET /api/admin/after-sales/assistant/settings` | 查询助手配置 |
| `PUT /api/admin/after-sales/assistant/settings` | 修改模式、金额上限、售后期限和自动拒绝开关 |
| `GET /api/admin/after-sales/assistant/auto/status` | 查看后台运行、今日结果、任务额度和模型 Token 用量 |
| `POST /api/admin/after-sales/assistant/{afterSaleId}/review` | 发起智能预审 |
| `GET /api/admin/after-sales/assistant/reviews/{reviewId}` | 查询或只读复核审核结果 |
| `POST /api/admin/after-sales/assistant/reviews/{reviewId}/confirm?decision=APPROVE\|REJECT` | 管理员确认同意或拒绝 |
| `POST /api/admin/after-sales/assistant/reviews/{reviewId}/cancel` | 取消待处理审核 |
| `GET /api/admin/after-sales/assistant/reviews/{reviewId}/audit` | 查询持久化审计时间线 |

`AgentAfterSaleClient` 通过 Nacos 服务名 `agent-service` 调用 Python。管理员原始 token 不下传，Gateway 验证身份后由本服务传递 `X-Admin-Id`；Python 和内部业务接口同时校验 `X-Internal-Token`。

`AfterSaleAssistantTools` 使用 `@McpTool` 发布八个工具：读取审核上下文、读取助手配置、领取有限批量的自动待审资料、读取自动处理统计、执行审批、读取执行结果、追加审核审计和读取审计时间线。自动待审查询按当前模式排除重复任务；切换为全量审核时可复用仍有效的预审结果，无需再次调用模型。写工具要求审核 ID、售后 ID、预期版本和明确决定；模型不能直接调用数据库，也不能绕过 Java 策略。

智能售后要求 `MCP_SERVER_ENABLED=true`。本地实验启动方式：

```bash
MCP_SERVER_ENABLED=true java -jar ai-service/target/ai-service-0.0.1-SNAPSHOT.jar
```

MCP 使用 WebMvc SSE，入口为 `/mcp/sse` 和 `/mcp/message`。`com.smart.ai.mcp.McpSecurityFilter` 校验内部服务凭证，生产环境仅开放内网访问并替换默认凭证。完整容器编排已开启 MCP，并配置订单服务和 Python 健康依赖。

## 审核可靠性

- 初审模型负责理由理解和总结，评审模型负责质量检查，最多三轮修订。
- 模型只能降低自动化等级，不能把风险申请升级为自动通过。
- `PREVIEW` 由后台自动分批预审但不执行；`SINGLE_AUTO` 由管理员逐笔触发；`ALL_AUTO` 由后台持续分批审核；`DISABLED` 不调用模型。升级旧配置时默认停用，避免意外全量运行。
- 自动通过金额上限默认 100 元，由 `order-service` 强制执行。
- 执行前复核售后版本和状态；自动执行还复核当前模式和 Java 策略。
- 执行异常先只读对账，不自动重放；每次状态变化追加到订单库审核审计。

## 主要配置

- `ALIYUN_API_KEY`
- `OPENAI_BASE_URL`、`OPENAI_MODEL`，默认模型为阿里云百炼 `qwen4-max`
- `REDIS_HOST`、`REDIS_PORT`、`REDIS_PASSWORD`
- `AI_CHAT_KEY_PREFIX`
- `INTERNAL_SERVICE_TOKEN`，生产 Profile 显式绑定到 `security.internal.token`，必须与订单服务和 Python 保持一致
- `MCP_SERVER_ENABLED`
- `NACOS_SERVER_ADDR`、`NACOS_NAMESPACE`、`NACOS_USERNAME`、`NACOS_PASSWORD`

模型地址、名称、对话参数和 Feign 超时见 [application.yml](src/main/resources/application.yml)。API Key 只通过环境变量提供。

## 构建与测试

```powershell
./mvnw.cmd -pl ai-service -am -DskipTests package
./mvnw.cmd -pl ai-service -am test
java -jar ai-service/target/ai-service-0.0.1-SNAPSHOT.jar
```

测试覆盖模型 JSON 分类、参数校验、页面指引、限量展示、两阶段确认、超时对账、MCP 安全和售后工具契约。Python 环境、真实业务验收和故障恢复说明见 `../smart-product-python/README.md`。
