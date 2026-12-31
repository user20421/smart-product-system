# Smart Product System

基于 Spring Cloud 与 Vue 的微服务商城项目，覆盖商品、库存、会员、购物车、订单、支付、履约售后和限时抢购完整流程。

本项目面向本地开发、部署演练和技术展示。支付、退款和物流采用模拟实现，其他业务流程、数据存储及中间件调用均真实执行。

## 功能概览

- **商品中心**：分类、品牌、SPU/SKU、上下架、图片上传和商品搜索。
- **库存中心**：库存预占、支付扣减、取消释放、售后回补和流水追踪。
- **会员中心**：管理员登录、普通会员注册登录、会员资料和收货地址。
- **交易流程**：购物车、下单、模拟支付、超时取消、自动发货、确认收货和售后退款。
- **限时抢购**：每 30 分钟统一选择 3 个商品，全部 SKU 七折，所有用户看到相同活动。
- **可靠性设计**：订单状态机、幂等请求、库存行锁与条件更新、下单库存恢复记录、售后自动回补、MQ 与数据库兜底、Outbox 和缓存防护。

## 技术栈

- **后端**：Java 21、Spring Boot、Spring Cloud、Nacos、Spring Cloud Gateway、OpenFeign、MyBatis-Plus、Flyway。
- **数据与中间件**：MySQL 主从复制、Redis/Redisson、RabbitMQ、Elasticsearch、MinIO（可选）。
- **前端**：Vue 3、TypeScript、Vite、Vue Router、Pinia、Element Plus。
- **工程化**：Maven 多模块、Docker Compose、Playwright、k6。

`common` 和各 `api` 模块是共享 JAR，随依赖它们的微服务一起构建，不单独运行。

## 项目结构

```text
smart-product-system/
├─ gateway/                    # 统一入口、鉴权、路由、跨域与限流
├─ catalog-service/            # 商品、分类、品牌、搜索、图片和抢购活动
├─ user-service/               # 管理员、会员、登录和收货地址
├─ inventory-service/          # 库存预占、扣减、释放和回补
├─ order-service/              # 购物车、订单、支付、履约和售后
├─ ai-service/                 # 会员对话、意图路由和可靠加购确认
├─ catalog-api/                # 商品 Feign 契约
├─ user-api/                   # 用户 Feign 契约
├─ inventory-api/              # 库存 Feign 契约
├─ smart-product-common/       # 通用技术能力与测试资源管理
├─ deploy/                     # 中间件、Sentinel、镜像和压测配置
├─ compose.yaml               # 开发基础设施
├─ compose.deploy.yaml        # 本机应用容器部署
├─ compose.prod.yaml          # 生产配置覆盖与鉴权加固
├─ compose.search.yaml        # 可选 Elasticsearch 部署配置
└─ NEXT_STEPS.md              # 详细运行与恢复指南
```

前端位于同级目录 `../smart-product-ui`，包含管理后台、商城、会员中心、购物车、结算和订单页面。

## 快速启动

### 环境准备

- JDK 21，并配置 `JAVA_HOME`。
- Node.js 24 和 npm。
- Docker Desktop。
- Python 3，仅运行压测脚本时需要。

### 启动基础设施

在后端项目目录执行：

```powershell
docker compose up -d
python deploy/mysql/configure_replica.py
```

默认启动 MySQL 主库与从库、Redis、RabbitMQ、Nacos 和 Elasticsearch。已有容器也可使用 `docker compose start` 启动。新环境首次启动后执行复制配置脚本，脚本会初始化复制位点并启用从库只读保护；已有复制只负责启动和检查，不重置位点。

### 启动后端

先构建可执行 JAR：

```powershell
./mvnw.cmd -DskipTests package
```

分别启动以下六个服务，可使用不同终端或 IntelliJ IDEA：

```powershell
java -jar user-service/target/user-service-0.0.1-SNAPSHOT.jar
java -jar inventory-service/target/inventory-service-0.0.1-SNAPSHOT.jar
java -jar catalog-service/target/catalog-service-0.0.1-SNAPSHOT.jar
java -jar order-service/target/order-service-0.0.1-SNAPSHOT.jar
java -jar ai-service/target/ai-service-0.0.1-SNAPSHOT.jar
java -jar gateway/target/gateway-0.0.1-SNAPSHOT.jar
```

### 启动前端

```powershell
cd ../smart-product-ui
npm ci
npm run dev
```

## 组件开关

| 组件 | 当前默认方式 |
| --- | --- |
| MySQL 主库（3306）与从库（3307）、Redis、RabbitMQ、Nacos | 默认启动 |
| 本地图片存储 | 默认使用 `D:/code/javaproject/smart-product-data/storage`，上传默认开启 |
| MinIO | 可选对象存储实现，默认不启动 |
| Elasticsearch | 默认启动并用于商品搜索，MySQL 搜索可显式切换 |
| Sentinel | 默认关闭，限流或熔断验证时开启 Dashboard 和对应客户端 |
| SkyWalking | 默认关闭，按需启用 |
| Seata | 未采用，当前使用本地事务、幂等补偿和可靠消息 |

开发和测试默认不启动五个微服务容器。只有实际部署或部署配置专项验证时，才使用完整的应用容器编排。

### MySQL 主从与 Redisson

- 主库负责全部写入和强一致查询；MySQL 商品搜索、分类树和品牌列表使用从库，延迟超过 5 秒、复制线程异常或查询失败时回退主库。
- 从库通过 `readonly_app` 只读账号访问，连接参数使用 `MYSQL_REPLICA_*` 配置；从库未启动时，商品服务仍可启动并提供主库查询，也可设置 `MYSQL_REPLICA_ENABLED=false` 完全关闭从库尝试。
- 商品抢购缓存重建使用 Redisson 自动续期锁和缓存双重检查；商品 Outbox、订单超时取消和支付恢复使用非阻塞任务互斥锁。
- Redis 使用 `noeviction` 保护会话与锁，公共缓存故障回源 MySQL 并限制本地回源并发，缓存删除失败自动重试；认证存储异常返回 `503`，不会绕过会话校验。
- 主库故障采用人工核验和切换，备份恢复及操作命令见 [详细恢复指南](NEXT_STEPS.md)。

## 演示入口与账号

- 商城：`http://127.0.0.1:5173/storefront`
- 管理后台：`http://127.0.0.1:5173/admin`
- 会员注册：`http://127.0.0.1:5173/member/register`
- Gateway：`http://127.0.0.1:8080`
- Nacos 3.0.3 控制台：`http://127.0.0.1:18080`
- MinIO 控制台：`http://127.0.0.1:9002`

本地账号：

- 管理员：`admin / Admin@123456`
- 演示会员：`deploy_user / Deploy@123456`

系统仅保留一个固定管理员和多个普通会员。管理员负责商品、库存、发货和售后审核，普通会员负责搜索、购买、收货和申请售后。

## 验证与压测

后端完整验证：

```powershell
./mvnw.cmd clean verify
```

前端验证：

```powershell
cd ../smart-product-ui
npm run build
npm run test:e2e
```

当前验证结果：

- 后端共享环境及 Testcontainers 隔离环境的完整 `clean verify` 均通过，包含 ES 搜索、MQ 联动、库存补偿和售后恢复专项测试。
- 前端 25 项浏览器测试通过，覆盖商城与会员游标翻页、后台导航和会员 AI。
- 开发测试数据对账通过，真实接口已验证指定页、深页、连续翻页无重复、错误游标和过深页码拒绝。
- 日常性能对比固定使用 40 个虚拟用户、每人 50 次请求（2000 次/轮），连续三轮错误率均为 0%；更高档位仅用于探索瓶颈。
- MySQL 主从只读三轮吞吐量为 252.36、307.98、315.18 req/s，P95 为 211.38、145.34、142.37ms；本轮默认 ES 路径三轮吞吐量为 570.96、888.39、983.63 req/s，P95 为 108.12、66.31、57.86ms，错误率均为 0%。
- 已实测持锁期间 Redis 停止与恢复、Gateway 和登录故障响应、原会话恢复，以及公共缓存降级和失效重试。
- Redis、MQ、ES 和 MySQL 故障专项均已完成，覆盖消息拓扑重建、索引重建、维护模式、MySQL 主库提升与切回，以及订单、支付、库存和搜索对账。
- Nacos 3.0.3 连续观察 1800 秒无重复配置推送；商品正常启动约 9 秒且不生成重复全量事件，手工全量重建 12030 个商品事件及索引对账通过。

压测脚本：

```powershell
python deploy/load/load_test.py smoke
python deploy/load/load_test.py baseline
python deploy/load/load_test.py cursor --rounds 3
python deploy/load/load_test.py sentinel
python deploy/load/load_test.py cleanup
```

压测使用独立商品、库存和临时会员，结束后自动清理。Sentinel 压测前需要启动 Dashboard，并为 Gateway 和订单服务设置 `SENTINEL_ENABLED=true`。

## 文档导航

- [详细运行、工程原则与恢复指南](NEXT_STEPS.md)
- [开发基础设施配置](compose.yaml)
- [本机应用容器部署配置](compose.deploy.yaml)
- [生产部署覆盖配置](compose.prod.yaml)
- [Elasticsearch 可选部署配置](compose.search.yaml)
- [压测执行与数据清理脚本](deploy/load/load_test.py)
- [开发测试数据重建与对账脚本](deploy/dev-data/rebuild.py)
- [Nacos 配置发布脚本](deploy/nacos/publish.py)
- [健康告警脚本](deploy/ops/health_check.py)
- [MySQL 轮换备份与空实例恢复验证](deploy/mysql/backup.py)
- [商品图片备份与恢复校验](deploy/storage/backup.py)
- [受保护的故障演练脚本](deploy/ops/fault_drill.py)
- [压测场景脚本](deploy/load/commerce.js)
- [Sentinel 规则](deploy/sentinel/rules/)

## 当前范围

- 本机及单机部署条件下，假定微服务和基础设施启动后持续可用。
- 支付、退款和物流为模拟实现，不连接第三方平台。
- 抢购与常规压测用于验证功能、并发正确性和当前负载下的稳定性，不作为生产容量承诺。
- 从库查询故障回退和备份恢复已覆盖；主库故障采用人工核验与切换，自动主库选举、多机房容灾和生产高可用不属于当前阶段范围。
