# Java 和 Python 鉴权：用户身份与服务身份分离

## 1. 外部用户：JWT + Redis 会话

管理员和会员登录后获得 `Bearer JWT`。JWT 包含用户 ID、用户名、角色、权限、过期时间和唯一会话 ID。

网关负责：

- 验证 HMAC 签名、签发方、接收方和有效期。
- 根据 JWT ID 检查 Redis 会话是否仍存在。
- 区分会员与管理员身份，并检查接口权限。
- 验证通过后写入 `X-User-Id` 等内部请求头。
- 清理外部请求伪造的身份头，禁止外部访问 `/api/internal/**`。

退出登录会删除 Redis 会话，即使 JWT 尚未到期也不能继续使用。

## 2. Java 调 Python

```text
Java ai-service
  │ X-Internal-Token：服务凭证
  │ X-Internal-Service：调用方名称
  │ X-Admin-Id：已验证的管理员 ID
  ▼
Python FastAPI
```

Feign 拦截器自动添加内部 Token 和服务名。Python 使用 `hmac.compare_digest` 校验 Token，并检查管理员 ID 是否合法。

用户 JWT 不直接转发给 Python；Java 网关先完成用户鉴权，内部 Token 再证明调用来自可信服务。

## 3. Python 调 Java

Python 通过 MCP SSE 调用 Java 时携带同一组内部身份请求头：

```text
Python MCP Client → Java MCP Filter → Java MCP Tool → order-service
```

Java MCP 过滤器使用常量时间比较校验内部 Token，失败返回 401。MCP 工具调用订单服务时仍使用内部接口鉴权。

真正执行售后审批时，还要通过 `reviewId`、售后状态、版本号和管理员归属等业务校验，Token 本身不能直接修改数据。

## 4. Python 内部控制

Python 普通函数和 LangGraph 节点之间不重复传递 JWT。入口鉴权后，通过以下信息控制流程：

- `admin_id`：操作管理员。
- `review_id`：一次审核流程。
- Redis 中的管理员归属、售后版本、状态和过期时间。
- Lua 原子状态转换，防止重复确认和并发执行。

## 5. 不同凭证的职责

| 凭证 | 用途 |
| --- | --- |
| 用户 JWT | 浏览器到 Java 网关的用户身份 |
| 内部服务 Token | Java 与 Python、MCP 和内部接口之间的服务身份 |
| Nacos accessToken | Python 注册、心跳、注销和配置读取 |
| 大模型 API Key | 调用阿里云模型 |

生产环境通过环境变量注入密钥和 Token，配置测试会验证非默认凭证能够贯穿 Java、Python 和 MCP 调用链。
