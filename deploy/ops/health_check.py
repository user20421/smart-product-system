import argparse
import base64
import json
import os
import shlex
import subprocess
import sys
import urllib.parse
import urllib.request


CONTAINERS = {
    'MySQL 主库': 'smart-product-mysql',
    'MySQL 从库': 'smart-product-mysql-replica',
    'Redis': 'smart-product-redis',
    'RabbitMQ': 'smart-product-rabbitmq',
    'Elasticsearch': 'smart-product-elasticsearch',
    'Nacos': 'smart-product-nacos',
}
APPS = {
    'Gateway': ('smart-product-gateway', 8080, '/actuator/health'),
    '商品服务': ('smart-product-catalog-service', 8081, '/actuator/health'),
    '用户服务': ('smart-product-user-service', 8082, '/actuator/health'),
    '库存服务': ('smart-product-inventory-service', 8083, '/actuator/health'),
    '订单服务': ('smart-product-order-service', 8087, '/actuator/health'),
    'AI 扩展服务': ('smart-product-ai-service', 8088, '/actuator/health'),
    'Python 智能体服务': ('smart-product-agent-service', 8090, '/healthz'),
}


def command(args):
    return subprocess.run(args, check=True, capture_output=True, text=True, timeout=30).stdout.strip()


def mysql(container, sql, include_headers=False):
    flags = '' if include_headers else '-N -B'
    script = f'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" {flags} -e ' + shlex.quote(sql)
    return command(['docker', 'exec', container, 'sh', '-c', script])


def redis(command_text):
    return command([
        'docker', 'exec', 'smart-product-redis', 'sh', '-c',
        'redis-cli --no-auth-warning -a "$REDIS_PASSWORD" ' + command_text,
    ])


def http_json(url, username=None, password=None):
    headers = {}
    if username is not None:
        token = base64.b64encode(f'{username}:{password or ""}'.encode()).decode()
        headers['Authorization'] = 'Basic ' + token
    request = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(request, timeout=10) as response:
        return json.load(response)


def integer_env(name, default):
    return int(os.environ.get(name, default))


class Report:
    def __init__(self):
        self.warnings = 0
        self.failures = 0

    def ok(self, name, detail):
        print(f'OK   {name}: {detail}')

    def warn(self, name, detail):
        self.warnings += 1
        print(f'WARN {name}: {detail}')

    def fail(self, name, detail):
        self.failures += 1
        print(f'FAIL {name}: {detail}')

    def run(self, name, check):
        try:
            check()
        except Exception as error:
            self.fail(name, f'{type(error).__name__}: {error}')


def check_containers(report):
    for name, container in CONTAINERS.items():
        def check(name=name, container=container):
            status = command(['docker', 'inspect', '--format', '{{.State.Health.Status}}', container])
            if status == 'healthy':
                report.ok(name, status)
            else:
                report.fail(name, f'容器状态={status}')
        report.run(name, check)


def check_redis(report):
    info = {}
    for line in redis('INFO memory').splitlines():
        if line.startswith(('used_memory:', 'maxmemory:')):
            key, value = line.split(':', 1)
            info[key] = int(value)
    maximum = info['maxmemory']
    used = info['used_memory']
    ratio = used / maximum if maximum else 1
    threshold = float(os.environ.get('OPS_REDIS_MEMORY_WARN_RATIO', '0.80'))
    detail = f'used={used}, max={maximum}, ratio={ratio:.1%}'
    if ratio >= threshold:
        report.warn('Redis 内存', detail)
    else:
        report.ok('Redis 内存', detail)
    policy = redis('CONFIG GET maxmemory-policy')
    if 'noeviction' in policy:
        report.ok('Redis 淘汰策略', 'noeviction')
    else:
        report.fail('Redis 淘汰策略', policy)


def check_replication(report):
    status = {}
    for line in mysql('smart-product-mysql-replica', 'SHOW REPLICA STATUS\\G', include_headers=True).splitlines():
        if ':' in line:
            key, value = line.strip().split(':', 1)
            status[key] = value.strip()
    threads = (status.get('Replica_IO_Running'), status.get('Replica_SQL_Running'))
    delay_text = status.get('Seconds_Behind_Source', 'NULL')
    delay = int(delay_text) if delay_text.isdigit() else None
    detail = f'IO={threads[0]}, SQL={threads[1]}, delay={delay_text}s'
    if threads != ('Yes', 'Yes'):
        report.fail('MySQL 复制', detail)
    elif delay is None or delay > integer_env('OPS_REPLICA_LAG_WARN_SECONDS', 5):
        report.warn('MySQL 复制', detail)
    else:
        report.ok('MySQL 复制', detail)


def check_outbox(report):
    pending, oldest = mysql(
        'smart-product-mysql',
        "SELECT COUNT(*), COALESCE(TIMESTAMPDIFF(SECOND, MIN(created_at), NOW()), 0) "
        "FROM smart_product_catalog.product_outbox "
        "WHERE status IN ('PENDING','RETRY') AND next_retry_at <= NOW()",
    ).split('\t')
    pending = int(pending)
    oldest = int(oldest)
    detail = f'可发布积压={pending}, 最老等待={oldest}s'
    if pending > integer_env('OPS_OUTBOX_WARN', 2000) or (pending and oldest > integer_env('OPS_OUTBOX_AGE_WARN_SECONDS', 300)):
        report.warn('商品 Outbox', detail)
    else:
        report.ok('商品 Outbox', detail)
    retention_days = integer_env('SEARCH_OUTBOX_RETENTION_DAYS', 7)
    expired = int(mysql(
        'smart-product-mysql',
        "SELECT COUNT(*) FROM smart_product_catalog.product_outbox "
        f"WHERE status='PUBLISHED' AND published_at < NOW() - INTERVAL {retention_days} DAY",
    ))
    if expired > integer_env('OPS_OUTBOX_EXPIRED_WARN', 50000):
        report.warn('Outbox 保留清理', f'待清理={expired}')
    else:
        report.ok('Outbox 保留清理', f'待清理={expired}')


def check_order_recovery(report):
    inventory = int(mysql(
        'smart-product-mysql',
        "SELECT COUNT(*) FROM smart_product_order.order_inventory_recovery "
        "WHERE status IN ('IN_PROGRESS','PENDING','RETRY') "
        "AND next_retry_at < NOW() - INTERVAL 5 MINUTE",
    ))
    after_sales = int(mysql(
        'smart-product-mysql',
        "SELECT COUNT(*) FROM smart_product_order.after_sale "
        "WHERE status='APPROVED' AND updated_at < NOW() - INTERVAL 5 MINUTE",
    ))
    detail = f'库存恢复超期={inventory}, 售后恢复超期={after_sales}'
    if inventory or after_sales:
        report.warn('订单与售后恢复', detail)
    else:
        report.ok('订单与售后恢复', detail)


def check_rabbitmq(report):
    username = os.environ.get('RABBITMQ_USER', 'smart_admin')
    password = os.environ.get('RABBITMQ_PASSWORD', 'Rabbit@123456')
    vhost = urllib.parse.quote(os.environ.get('RABBITMQ_VHOST', 'smart-product'), safe='')
    base = os.environ.get('RABBITMQ_MANAGEMENT_URI', 'http://127.0.0.1:15672')
    queues = {
        'product.search.queue': integer_env('OPS_RABBITMQ_BACKLOG_WARN', 2000),
        'order.payment.expiration.cancel': integer_env('OPS_RABBITMQ_BACKLOG_WARN', 2000),
        'product.search.dead-letter.queue': 0,
    }
    for queue, threshold in queues.items():
        data = http_json(f'{base}/api/queues/{vhost}/{queue}', username, password)
        messages = int(data.get('messages', 0))
        detail = f'messages={messages}'
        if messages > threshold:
            report.warn(f'RabbitMQ {queue}', detail)
        else:
            report.ok(f'RabbitMQ {queue}', detail)


def check_elasticsearch(report):
    base = os.environ.get('ELASTICSEARCH_URI', 'http://127.0.0.1:9200').rstrip('/')
    health = http_json(base + '/_cluster/health')
    status = health['status']
    if status == 'red':
        report.fail('Elasticsearch', status)
    elif status == 'yellow':
        report.warn('Elasticsearch', status)
    else:
        report.ok('Elasticsearch', status)
    index = os.environ.get('SEARCH_INDEX_NAME', 'products')
    count = http_json(f'{base}/{index}/_count')['count']
    report.ok('Elasticsearch 商品索引', f'documents={count}')


def check_nacos(report):
    base = os.environ.get('NACOS_CONSOLE_URL', 'http://127.0.0.1:18080').rstrip('/')
    health = http_json(base + '/v3/console/health/readiness')
    if health.get('data') == 'ok':
        report.ok('Nacos 配置中心', 'ready')
    else:
        report.fail('Nacos 配置中心', json.dumps(health, ensure_ascii=False))


def check_apps(report):
    container_mode = os.environ.get('OPS_APP_CHECK_MODE') == 'container'
    for name, (container, port, health_path) in APPS.items():
        def check(name=name, container=container, port=port, health_path=health_path):
            if container_mode:
                status = command(['docker', 'inspect', '--format', '{{.State.Health.Status}}', container])
                if status == 'healthy':
                    report.ok(name, status)
                else:
                    report.fail(name, f'容器状态={status}')
            else:
                health = http_json(f'http://127.0.0.1:{port}{health_path}')
                if health.get('status') == 'UP':
                    report.ok(name, 'UP')
                else:
                    report.fail(name, json.dumps(health, ensure_ascii=False))
        report.run(name, check)


def main():
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    parser = argparse.ArgumentParser(description='Smart Product 基础设施与业务健康告警')
    parser.add_argument('--apps', action='store_true', help='同时要求七个本地业务服务健康')
    args = parser.parse_args()
    report = Report()
    check_containers(report)
    report.run('Redis 内存与策略', lambda: check_redis(report))
    report.run('MySQL 复制', lambda: check_replication(report))
    report.run('商品 Outbox', lambda: check_outbox(report))
    report.run('订单与售后恢复', lambda: check_order_recovery(report))
    report.run('RabbitMQ 队列', lambda: check_rabbitmq(report))
    report.run('Elasticsearch', lambda: check_elasticsearch(report))
    report.run('Nacos', lambda: check_nacos(report))
    if args.apps:
        check_apps(report)
    print(f'汇总: warnings={report.warnings}, failures={report.failures}')
    return 2 if report.failures else (1 if report.warnings else 0)


if __name__ == '__main__':
    raise SystemExit(main())
