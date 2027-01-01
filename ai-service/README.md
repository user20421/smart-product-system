# ai-service

[返回项目总览](../README.md)

AI 扩展服务提供会员对话、商品与订单辅助查询，以及经过明确确认的购物车操作。核心商城和交易流程不依赖该服务。

- 默认地址：`127.0.0.1:8088`
- 数据存储：Redis，无独立 MySQL 数据库
- 依赖：OpenAI 兼容模型接口、Redis、Nacos
- 启动类：`com.smart.ai.AiServiceApplication`

## 接口

| 接口 | 用途 |
| --- | --- |
| `POST /api/member/ai/chat` | 会员对话和意图处理 |
| `DELETE /api/member/ai/conversations/{conversationId}` | 清理会话上下文 |
| `POST /api/member/ai/actions/{actionId}/confirm` | 确认执行待处理加购操作 |
| `POST /api/member/ai/actions/{actionId}/cancel` | 取消待处理操作 |

服务通过 [catalog-api](../catalog-api/README.md) 查询商品和活动，通过 `OrderClient`、`OrderCartClient` 调用 `order-service` 的受保护内部接口。

## 对话与操作状态

- 对话历史和指代上下文使用 30 分钟 TTL。
- 写操作先生成预览，用户确认后才调用传统业务接口，执行时重新校验会员身份、商品和业务状态。
- 待确认操作使用 Redis Hash 与 Lua CAS 完成确认、取消、过期、替换和退出登录状态流转。
- 终态记录保留 1 小时；Redis 故障导致预览丢失后必须重新生成，不直接执行写操作。
- AI 不绕过权限、库存或订单状态校验，实际加购仍由 `order-service` 完成。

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

测试覆盖意图处理、会话记忆、待确认操作、加购状态机和 Redis 故障恢复。前端另有会员 AI 浏览器测试。
