# user-service

[返回项目总览](../README.md)

用户中心负责固定管理员、普通会员、登录会话、会员资料和收货地址。

- 默认地址：`127.0.0.1:8082`
- 数据库：`smart_product_system`
- 依赖：MySQL、Redis、Nacos
- 启动类：`com.smart.user.UserServiceApplication`

## 身份模型

- 系统仅保留一个固定管理员 `admin`，不开放新增管理员入口。
- 普通会员通过注册接口创建，会员与管理员使用独立登录接口和 Redis 会话。
- 登录成功后签发 JWT，并保存可撤销的服务端会话；退出登录会删除会话。
- `user-service` 与 `gateway` 必须共用相同的 `JWT_SECRET`。
- 密码使用 Spring Security Crypto 处理，生产凭证通过环境变量注入。
- 生产启用 `ADMIN_BOOTSTRAP_ENABLED=true` 时，`AdminBootstrapRunner` 仅在空用户表中创建管理员、角色、权限和关联关系；使用 `ADMIN_BOOTSTRAP_USERNAME` 与 `ADMIN_BOOTSTRAP_PASSWORD`，重复启动不会覆盖现有账号。密码至少 12 字节，BCrypt 最多接受 72 个 UTF-8 字节，弱密码会阻止启动。

## 接口分组

| 接口前缀 | 用途 |
| --- | --- |
| `/api/auth/login`、`/api/auth/me`、`/api/auth/logout` | 管理员登录、资料和退出 |
| `/api/member/auth/register`、`/login`、`/logout` | 会员注册、登录和退出 |
| `/api/member/me` | 会员资料查询与修改 |
| `/api/member/addresses/**` | 会员收货地址管理和默认地址设置 |
| `/api/internal/members/**` | 下单时查询会员地址，由内部服务凭证保护 |

## 数据所有权

Flyway 迁移位于 `src/main/resources/db/migration`，核心表包括：

- `sys_user`、`sys_role`、`sys_permission`
- `sys_user_role`、`sys_role_permission`
- `member_user`、`member_address`

历史迁移保持不可变，角色和权限调整通过新的迁移完成。其他服务通过 [user-api](../user-api/README.md) 查询地址，不直接访问用户库。

## 会话与故障边界

- JWT 默认有效期为 7200 秒，可通过 Nacos 的 `security.jwt.expires-seconds` 调整。
- Redis 会话用于主动退出和服务器端撤销，Gateway 每次受保护请求都会校验。
- 关闭浏览器标签页不会主动退出；会话在过期前仍可恢复。主动退出后可切换其他身份。
- Redis 故障时登录、退出和受保护请求可能返回 `503`，不会绕过会话校验。

## 主要配置

- `MYSQL_HOST`、`MYSQL_DATABASE`、`MYSQL_USER`、`MYSQL_PASSWORD`
- `REDIS_HOST`、`REDIS_PORT`、`REDIS_PASSWORD`
- `JWT_SECRET`
- `ADMIN_BOOTSTRAP_ENABLED`、`ADMIN_BOOTSTRAP_USERNAME`、`ADMIN_BOOTSTRAP_PASSWORD`
- `NACOS_SERVER_ADDR`、`NACOS_NAMESPACE`、`NACOS_USERNAME`、`NACOS_PASSWORD`
- `SERVER_ADDRESS`、`SERVER_PORT`

默认值见 [application.yml](src/main/resources/application.yml)，会话时长等非敏感配置位于 Nacos。

## 构建与测试

```powershell
./mvnw.cmd -pl user-service -am -DskipTests package
./mvnw.cmd -pl user-service -am test
java -jar user-service/target/user-service-0.0.1-SNAPSHOT.jar
```

数据库集成测试覆盖迁移、管理员、会员和地址数据。跨服务身份与前端角色隔离由 Gateway 测试和 Playwright 身份测试共同验证。
