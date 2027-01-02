# 部署与配置指南

[返回项目总览](../README.md)

本文说明配置来源、本地容器部署、生产部署和可选组件。日常开发快速启动见根 [README](../README.md)。

## 配置来源

每项配置只保留一个主要来源：

| 来源 | 内容 |
| --- | --- |
| 各模块 `application.yml` | 稳定框架配置、本地安全默认值和环境变量占位 |
| `application-local.yml` | 本地非敏感差异 |
| `application-prod.yml` | 生产约束、日志和必须显式提供的配置 |
| 环境变量 | 数据库、中间件地址、凭证、JWT、内部服务凭证和模型 API Key |
| Nacos | 搜索、恢复周期、会话时长、Gateway 超时及 Python 模型/调度等非敏感运维配置 |

`local` 使用 `optional:nacos`，允许配置中心离线启动；`prod` 开启 Nacos Config `fail-fast`，配置中心不可用时阻止服务带错误配置启动。Python 同样在启动时读取 `agent-service.yaml`：本地缺失可回退 `.env`，生产设置 `NACOS_CONFIG_REQUIRED=true`，读取失败会阻止启动。进程环境变量优先于 Nacos，Nacos 优先于本地 `.env`。当前 Python 配置在启动时固定，修改后重启实例，不默认提供动态刷新。

Nacos Server 与客户端统一使用 `3.0.3`。配置模板位于 `deploy/nacos/config/local` 和 `deploy/nacos/config/prod`，两个环境使用不同命名空间。条件 Bean、搜索后端、调度配置和模型客户端等修改后需要重启对应服务；支持动态监听的配置才可实时生效。

## Compose 文件

- `compose.yaml`：开发基础设施及可选中间件 Profile。
- `compose.deploy.yaml`：六个 Java 服务、Python 智能体服务和前端的容器构建与运行。
- `compose.prod.yaml`：生产 Profile、镜像名称、鉴权和必需环境变量覆盖。
- `compose.search.yaml`：显式声明商品服务使用 Elasticsearch 及其健康依赖；当前基础编排已默认启动 ES。

后端镜像使用 Java 21 JRE 和 UID/GID `10001` 的非 root 用户。Python 镜像由 `../smart-product-python/deploy/docker/agent.Dockerfile` 构建，使用 Python 3.12、锁定依赖和相同的非 root UID/GID。前端由 `../smart-product-ui/deploy/docker/frontend.Dockerfile` 多阶段构建，Nginx 配置位于 `../smart-product-ui/deploy/nginx.conf`。

## 本地应用容器演练

先停止本项目同名开发 JAR，避免端口冲突和重复占用内存，然后构建：

```powershell
./mvnw.cmd -DskipTests package
docker compose -f compose.yaml -f compose.deploy.yaml up -d --build
```

默认使用 `local` Profile、现有开发数据卷和 Elasticsearch，启动六个 Java 服务、Python 智能体及前端。AI 服务自动开启 MCP，Python 以 `agent-service` 注册到 Nacos。MinIO、SkyWalking 和 Sentinel 仍由各自 Profile 控制。启动前必须设置 `ALIYUN_API_KEY`。

常用命令：

```bash
docker compose -f compose.yaml -f compose.deploy.yaml ps
docker logs --tail 100 smart-product-catalog-service
OPS_APP_CHECK_MODE=container python deploy/ops/health_check.py --apps
```

商城入口为 `http://127.0.0.1:5173/storefront`，Gateway 为 `http://127.0.0.1:8080`，Python 健康检查为 `http://127.0.0.1:8090/healthz`。基础镜像默认通过 DaoCloud 拉取，可使用 `BACKEND_BASE_IMAGE`、`PYTHON_BASE_IMAGE`、`NODE_BASE_IMAGE`、`NGINX_BASE_IMAGE` 覆盖。

## 生产部署

生产覆盖启用 `prod` Profile、Nacos 客户端与控制台鉴权，并要求显式提供密码和密钥。应用数据库使用正式迁移，不复用包含 `local` 种子迁移记录的开发库。

### 1. 准备环境文件

```bash
cp .env.example .env
```

替换所有 `change_me`、数据库账号、JWT、内部服务凭证、Nacos 密钥和前端域名。设置 `ADMIN_BOOTSTRAP_PASSWORD` 为独立强密码；生产用户服务启动时仅在空用户表中创建管理员及其 RBAC 关系，已有用户时直接跳过。该密码只通过环境变量提供，不写入日志。Java 的 `OPENAI_BASE_URL` 以 `/compatible-mode` 结尾，Python 的 `AGENT_OPENAI_BASE_URL` 以 `/compatible-mode/v1` 结尾，两者不可混用。`NACOS_AUTH_TOKEN` 必须是解码后不少于 32 字节的 Base64 字符串，可执行：

```bash
python -c "import secrets,base64;print(base64.b64encode(secrets.token_bytes(48)).decode())"
```

图片相关目录有两种含义：

- `LOCAL_STORAGE_DIR=/var/lib/smart-product/storage`：宿主机目录，可按服务器实际路径调整。
- `STORAGE_LOCAL_DIR=/app/storage`：容器内固定路径。

创建并授权宿主机目录，自定义路径时同步替换：

```bash
sudo install -d -o 10001 -g 10001 -m 750 /var/lib/smart-product/storage
```

### 2. 加载宿主机脚本环境

Compose 会自动读取 `.env`，直接运行在部署主机上的 Python 脚本不会自动加载该文件。在 Bash 中执行：

```bash
set -a
. ./.env
set +a
export NACOS_SERVER_ADDR=127.0.0.1:8848
```

这里的环境文件需要采用 Shell 可安全解析的格式。`NACOS_SERVER_ADDR` 对宿主机脚本使用可访问的 Nacos 地址；容器内应用仍由 `compose.deploy.yaml` 固定使用 `nacos:8848`。远程执行脚本时改为对应可访问地址。

### 3. 启动基础设施并初始化

```bash
docker compose -f compose.yaml -f compose.prod.yaml up -d mysql mysql-replica redis rabbitmq elasticsearch nacos
python deploy/mysql/configure_replica.py
python deploy/nacos/bootstrap_auth.py
NACOS_NAMESPACE=prod python deploy/nacos/publish.py --profile prod
```

`configure_replica.py` 对新副本读取当前主库位点，已有复制只启动和检查。`bootstrap_auth.py` 先尝试登录，仅在需要时初始化管理员，可重复执行。`publish.py` 会检查并创建目标命名空间，再发布包括 `agent-service.yaml` 在内的全部配置；鉴权开启时先换取访问令牌。远程部署时通过 `NACOS_CONSOLE_URL` 指定可访问的 Nacos 3 控制台地址。`NACOS_NAMESPACE` 必须与 `.env` 一致。

数据库账号脚本 `deploy/mysql/init/02-create-app-users.sh` 只在新数据卷首次初始化时自动执行。已有数据卷的凭据变更通过账号轮换流程处理，不能靠删除数据卷完成。

发布本地 Nacos 配置时使用：

```bash
python deploy/nacos/publish.py --profile local
```

### 4. 构建并启动应用

```bash
docker compose -f compose.yaml -f compose.deploy.yaml -f compose.prod.yaml up -d --build
```

### 5. 验证

```bash
export OPS_APP_CHECK_MODE=container
python deploy/ops/health_check.py --apps
python deploy/load/load_test.py cursor --rounds 3
python deploy/mysql/backup.py create --verify
STORAGE_LOCAL_DIR=/var/lib/smart-product/storage python deploy/storage/backup.py create --verify
```

浏览器测试在前端项目执行 `npm run test:e2e`。自定义图片目录时，最后一条命令同步替换为宿主机路径。

`deploy/ops/seed_validation_data.py` 和 `deploy/dev-data/rebuild.py` 只用于空库验收，正式部署不要执行测试数据脚本。

## 可选组件

### MinIO

默认停用。需要对象存储时：

```bash
docker compose --profile minio up -d minio
```

设置 `STORAGE_TYPE=minio` 并配置 `STORAGE_ENDPOINT`、`STORAGE_ACCESS_KEY`、`STORAGE_SECRET_KEY`、`STORAGE_BUCKET`。本地存储模式下这些连接参数不参与文件读写。

### Sentinel

```bash
docker compose --profile sentinel up -d sentinel
```

本地 Dashboard 为 `http://127.0.0.1:8858`，默认账号 `sentinel / sentinel`。为 Gateway、商品或订单服务设置 `SENTINEL_ENABLED=true`，规则位于 `deploy/sentinel/rules`，通过 Nacos 的 `SENTINEL_GROUP` 发布。

### SkyWalking

```bash
docker compose --profile observability up -d skywalking-oap skywalking-ui
bash deploy/skywalking/prepare-agent.sh
bash deploy/skywalking/start-with-agent.sh <服务名> <可执行JAR路径>
```

SkyWalking UI 为 `http://127.0.0.1:18088`，Agent 默认上报到 `127.0.0.1:11800`。OAP/UI 为 `10.4.0`，Java Agent 为 `9.8.0`；生产日志输出带 TraceId 的 JSON。

## 部署检查

```bash
docker compose -f compose.yaml config --quiet
docker compose -f compose.yaml -f compose.deploy.yaml config --quiet
docker compose -f compose.yaml -f compose.deploy.yaml -f compose.prod.yaml --env-file .env config --quiet
```

生产部署后的健康检查、备份和恢复步骤见 [运维指南](operations.md)。
