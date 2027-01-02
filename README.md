# Smart Product System

基于 Spring Cloud 与 Vue 的微服务商城，覆盖商品、库存、会员、购物车、订单、支付、履约售后和限时抢购流程。

项目用于本地开发、部署演练和技术展示。支付、退款和物流采用模拟实现，其他业务流程、数据库及中间件调用均真实执行。

## 功能与角色

- **商城与会员**：商品搜索、注册登录、资料与地址、购物车、下单、支付、确认收货和售后申请。
- **管理后台**：分类、品牌、SPU/SKU、图片、库存、发货、传统售后审核和智能售后助手；系统仅保留一个固定管理员。
- **限时抢购**：每 30 分钟统一选择 3 个 SPU，全部 SKU 七折，同一窗口内所有用户看到相同活动。
- **可靠性**：订单状态机、幂等请求、库存条件更新、Outbox、MQ 确认与补偿、缓存防护及自动恢复。
- **AI 扩展**：会员对话、商品与订单查询、加购二次确认，以及由 LangGraph 初审与评审模型协作的智能售后预审、受控执行和持久化审计；不替代核心交易规则。

## 总体架构

```mermaid
flowchart LR
    UI[Vue 3 前端] --> GW[Gateway]
    GW --> USER[user-service]
    GW --> CATALOG[catalog-service]
    GW --> INVENTORY[inventory-service]
    GW --> ORDER[order-service]
    GW --> AI[ai-service]
    ORDER -->|Feign| USER
    ORDER -->|Feign| CATALOG
    ORDER -->|Feign| INVENTORY
    AI -->|Feign| CATALOG
    AI -->|Feign| ORDER
    AI -->|Nacos / Feign| AGENT[agent-service Python]
    AGENT -->|MCP / SSE| AI
    USER --> DB[(MySQL)]
    CATALOG --> DB
    INVENTORY --> DB
    ORDER --> DB
    GW --> REDIS[(Redis)]
    USER --> REDIS
    CATALOG --> REDIS
    ORDER --> REDIS
    AI --> REDIS
    CATALOG --> MQ[RabbitMQ]
    ORDER --> MQ
    CATALOG --> ES[Elasticsearch]
```

MySQL 是业务数据的权威来源。主库负责写入和强一致查询，从库只承担允许延迟的商品读操作；缓存、消息和搜索索引均可根据数据库记录恢复。

## 模块导航

### 可启动服务

| 模块 | 职责 | 默认端口 |
| --- | --- | --- |
| [gateway](gateway/README.md) | 统一路由、鉴权、跨域、安全响应头和限流 | 8080 |
| [catalog-service](catalog-service/README.md) | 商品、分类、品牌、搜索、图片和抢购 | 8081 |
| [user-service](user-service/README.md) | 管理员、会员、登录会话和收货地址 | 8082 |
| [inventory-service](inventory-service/README.md) | 仓库、库存预占、扣减、释放、回补和流水 | 8083 |
| [order-service](order-service/README.md) | 购物车、订单、支付、履约和售后 | 8087 |
| [ai-service](ai-service/README.md) | 会员 AI、智能售后管理入口和 MCP 工具 | 8088 |

### 共享模块

- [catalog-api](catalog-api/README.md)：商品内部查询、商城查询和活动的 Feign 契约。
- [user-api](user-api/README.md)：会员收货地址的 Feign 契约。
- [inventory-api](inventory-api/README.md)：库存可用量、预占、扣减、释放和回补契约。
- [smart-product-common](smart-product-common/README.md)：通用响应、Web 安全、MyBatis-Plus 和集成测试资源。

共享模块构建为 JAR，由使用它们的服务引入，不单独启动。

前端位于同级目录 `../smart-product-ui`，其功能、结构和命令见前端根 `README.md`。Python 智能体服务位于 `../smart-product-python`，使用独立 Conda 环境、FastAPI 和 LangGraph，通过 Nacos 服务名 `agent-service` 提供智能售后初审、评审、状态编排和受控执行，默认端口 `8090`。支持自动预审、单笔自动审核、全部自动审核和停用四种模式，后台任务分批限量运行。服务发现与鉴权、非敏感 Nacos 配置读取和本地配置兜底均已接入。

## 快速启动

### 环境要求

- JDK 21，并配置 `JAVA_HOME`。
- Node.js 24 和 npm。
- Docker Desktop。
- Python 3，用于 MySQL 复制配置、健康检查、备份和压测脚本。
- Conda 与 Python 3.12，用于独立智能体服务；完整容器部署时可不安装本地 Conda 环境。
- `ALIYUN_API_KEY`，供会员 AI 和智能售后真实模型调用。

### 1. 启动基础设施

在后端根目录执行：

```powershell
docker compose up -d
python deploy/mysql/configure_replica.py
```

默认启动 MySQL 主从、Redis、RabbitMQ、Nacos 和 Elasticsearch。首次创建从库后执行复制配置；已有复制时脚本只启动并检查，不重置位点。

### 2. 构建并启动后端

```powershell
./mvnw.cmd -DskipTests package
```

分别在六个终端启动：

```powershell
java -jar user-service/target/user-service-0.0.1-SNAPSHOT.jar
java -jar inventory-service/target/inventory-service-0.0.1-SNAPSHOT.jar
java -jar catalog-service/target/catalog-service-0.0.1-SNAPSHOT.jar
java -jar order-service/target/order-service-0.0.1-SNAPSHOT.jar
$env:MCP_SERVER_ENABLED="true"; java -jar ai-service/target/ai-service-0.0.1-SNAPSHOT.jar
java -jar gateway/target/gateway-0.0.1-SNAPSHOT.jar
```

### 3. 启动 Python 智能体

```powershell
cd ../smart-product-python
conda run -n smart-product-python python -m uvicorn app.main:app --host 127.0.0.1 --port 8090
```

首次使用先按该项目 `README.md` 创建环境并配置 `.env`。

### 4. 启动前端

```powershell
cd ../smart-product-ui
npm ci
npm run dev
```

## 本地入口与账号

- 商城：`http://127.0.0.1:5173/storefront`
- 管理后台：`http://127.0.0.1:5173/admin`
- 会员注册：`http://127.0.0.1:5173/member/register`
- Gateway：`http://127.0.0.1:8080`
- Python 智能体健康检查：`http://127.0.0.1:8090/healthz`
- Nacos 控制台：`http://127.0.0.1:18080`

本地演示账号：

- 管理员：`admin / Admin@123456`
- 演练会员：`deploy_user / Deploy@123456`

这些凭据仅用于本地环境，生产部署必须替换所有开发默认凭证。

## 组件默认状态

| 组件或能力 | 默认方式 |
| --- | --- |
| MySQL 主库与从库、Redis、RabbitMQ、Nacos、Elasticsearch | 启动 |
| 商品搜索 | Elasticsearch，可设置 `SEARCH_BACKEND=mysql` |
| 商品图片 | 本地持久化目录，上传开启 |
| MinIO | 可选，使用 `minio` Profile 启动 |
| Sentinel Dashboard、SkyWalking | 按需启用对应 Profile |
| 后端与前端应用容器 | 仅部署或部署验证时启动 |
| AI 与 Python 智能体 | 独立扩展服务，智能售后需开启 Java MCP；核心交易不依赖其可用性 |

Redis 固定使用 `noeviction` 保护会话与锁。MySQL 固定两台实例，主库严重故障由开发和运维人工核验、切换与对账。

## 基础验证

```powershell
./mvnw.cmd clean verify
python deploy/ops/health_check.py --apps
cd ../smart-product-ui
npm run build
npm run test:e2e
```

测试资源、隔离测试、压测标准和历史结果见 [测试指南](docs/testing.md)。

## 文档导航

- [部署与配置指南](docs/deployment.md)
- [运维与故障恢复指南](docs/operations.md)
- [测试与压测指南](docs/testing.md)
- [工程原则与故障边界](docs/engineering.md)

## 当前范围

- 面向本机和单机部署演练，不包含自动主库选举、多机房容灾或生产容量承诺。
- 支付、退款和物流为模拟实现，不连接第三方平台。
- 图片默认保存在宿主机持久化目录，MinIO 作为可选对象存储实现。
- 监控、日志、备份和恢复入口用于支持开发及运维人员定位问题并完成补偿。
