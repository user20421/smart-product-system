# MySQL 主从：读查询分担与自动回退

## 1. 拓扑

```text
业务写入 → MySQL 主库
              │ ROW binlog
              ▼
          MySQL 从库
              │
              └→ 商品只读查询
```

主库和从库均使用 MySQL 8.4.13，主库端口为 3306，从库端口为 3307。两台实例使用不同的 `server-id`，开启 ROW 格式 binlog，日志默认保留 7 天。

## 2. 复制配置

`deploy/mysql/configure_replica.py` 负责：

1. 读取主库当前 binlog 文件和位点。
2. 配置从库的复制源、账号和起点。
3. 启动 `REPLICA`。
4. 开启 `read_only` 和 `super_read_only`，防止误写从库。
5. 等待 IO、SQL 复制线程均为 `Yes`。

账号按职责授权：复制账号只有复制权限，应用只读账号只有查询及复制状态查看权限。

## 3. 哪些查询走从库

`catalog-service` 使用独立的只读 Hikari 数据源，连接池最多 2 个连接，承担：

- 商城商品分页和游标查询。
- 商品总数查询。
- 有效分类和品牌查询。

写入、后台管理及需要强一致读取的业务仍使用主库。

## 4. 延迟检查与回退

每次从库查询前检查：

- `Replica_IO_Running = Yes`
- `Replica_SQL_Running = Yes`
- `Seconds_Behind_Source <= 5` 秒

不满足条件或查询异常时返回空结果，由上层自动改用主库；从库恢复后，后续查询再次使用从库。

```text
只读请求 → 从库健康？ → 是：读从库
                     → 否：读主库
```

## 5. 边界

主从复制可能存在延迟，因此只用于允许短暂延迟的商城查询。项目没有配置主库自动故障切换；主库故障时写入暂停，由运维和开发处理。这样避免把“读扩展”误当成“完整高可用”。

核心代码：`catalog-service/.../search/service/ReplicaCatalogQueryService.java`。
