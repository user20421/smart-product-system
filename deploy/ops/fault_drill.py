import argparse
import base64
import json
import os
import shlex
import subprocess
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
TARGETS = {
    'redis': 'smart-product-redis',
    'rabbitmq': 'smart-product-rabbitmq',
    'elasticsearch': 'smart-product-elasticsearch',
}
APPS = {
    8080: '/actuator/health',
    8081: '/actuator/health',
    8082: '/actuator/health',
    8083: '/actuator/health',
    8087: '/actuator/health',
    8088: '/actuator/health',
    8090: '/healthz',
}


def run(args, timeout=60):
    return subprocess.run(args, check=True, capture_output=True, text=True, timeout=timeout).stdout.strip()


def mysql(sql):
    script = 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -N -B -e ' + shlex.quote(sql)
    return run(['docker', 'exec', 'smart-product-mysql', 'sh', '-c', script])


def http_json(url, username=None, password=None):
    headers = {}
    if username is not None:
        token = base64.b64encode(f'{username}:{password or ""}'.encode()).decode()
        headers['Authorization'] = 'Basic ' + token
    with urllib.request.urlopen(urllib.request.Request(url, headers=headers), timeout=10) as response:
        return json.load(response)


def wait_until(check, description, timeout=120):
    deadline = time.monotonic() + timeout
    last_error = None
    while time.monotonic() < deadline:
        try:
            if check():
                print(f'已恢复: {description}')
                return
        except Exception as error:
            last_error = error
        time.sleep(2)
    raise TimeoutError(f'{description} 恢复超时: {last_error}')


def container_healthy(container):
    return run(['docker', 'inspect', '--format', '{{.State.Health.Status}}', container]) == 'healthy'


def apps_healthy():
    return all(
        http_json(f'http://127.0.0.1:{port}{health_path}').get('status') == 'UP'
        for port, health_path in APPS.items()
    )


def data_snapshot():
    values = mysql(
        'SELECT (SELECT COUNT(*) FROM smart_product_catalog.product_spu), '
        '(SELECT COUNT(*) FROM smart_product_order.order_info), '
        '(SELECT COUNT(*) FROM smart_product_inventory.inventory_stock), '
        '(SELECT COUNT(*) FROM smart_product_order.payment_record)'
    )
    return tuple(int(value) for value in values.split('\t'))


def maintenance_enabled():
    with urllib.request.urlopen(
        'http://127.0.0.1:8848/nacos/v1/cs/configs?dataId=gateway.yaml&group=DEFAULT_GROUP',
        timeout=10,
    ) as response:
        content = response.read().decode()
    section = content.split('maintenance:', 1)
    return len(section) == 2 and 'enabled: true' in section[1]


def set_maintenance(action):
    run([sys.executable, str(ROOT / 'deploy' / 'nacos' / 'set_maintenance.py'), action], timeout=30)


def rabbitmq_queue(queue):
    username = os.environ.get('RABBITMQ_USER', 'smart_admin')
    password = os.environ.get('RABBITMQ_PASSWORD', 'Rabbit@123456')
    vhost = urllib.parse.quote(os.environ.get('RABBITMQ_VHOST', 'smart-product'), safe='')
    base = os.environ.get('RABBITMQ_MANAGEMENT_URI', 'http://127.0.0.1:15672')
    return http_json(f'{base}/api/queues/{vhost}/{queue}', username, password)


def preflight(target, container):
    if not container_healthy('smart-product-mysql'):
        raise RuntimeError('MySQL 主库不健康，拒绝演练')
    if not container_healthy(container):
        raise RuntimeError('目标容器不健康，拒绝演练')
    wait_until(apps_healthy, '七个业务服务', timeout=15)
    if target == 'rabbitmq':
        for queue in ('product.search.queue', 'order.payment.expiration.cancel', 'product.search.dead-letter.queue'):
            messages = int(rabbitmq_queue(queue).get('messages', 0))
            if messages:
                raise RuntimeError(f'{queue} 仍有 {messages} 条消息，先完成业务补偿再演练')
    if target == 'elasticsearch':
        base = os.environ.get('ELASTICSEARCH_URI', 'http://127.0.0.1:9200').rstrip('/')
        if http_json(base + '/_cluster/health')['status'] == 'red':
            raise RuntimeError('Elasticsearch 当前为 red，拒绝演练')
        count = http_json(base + '/products/_count')['count']
        print(f'ES 索引基线: {count}')
    print(f'业务数据基线: {data_snapshot()}')


def verify_target(target):
    if target == 'redis':
        output = run([
            'docker', 'exec', 'smart-product-redis', 'sh', '-c',
            'redis-cli --no-auth-warning -a "$REDIS_PASSWORD" ping',
        ])
        if output != 'PONG':
            raise RuntimeError(output)
    elif target == 'rabbitmq':
        for queue in ('product.search.queue', 'order.payment.expiration.cancel', 'product.search.dead-letter.queue'):
            print(f'{queue}: {rabbitmq_queue(queue).get("messages", 0)} 条消息')
    else:
        base = os.environ.get('ELASTICSEARCH_URI', 'http://127.0.0.1:9200').rstrip('/')
        status = http_json(base + '/_cluster/health')['status']
        if status == 'red':
            raise RuntimeError('Elasticsearch 仍为 red')
        print(f'ES 恢复后索引文档数: {http_json(base + "/products/_count")["count"]}')


def drill(target, execute):
    container = TARGETS[target]
    if not execute:
        print(f'演练计划: 停止并恢复 {container}，前后检查维护模式、服务健康和业务数据。')
        print('确认本机允许短暂故障后，添加 --execute 执行。')
        return
    preflight(target, container)
    before = data_snapshot()
    already_in_maintenance = maintenance_enabled()
    maintenance_changed = False
    fault_injected = False
    succeeded = False
    try:
        if not already_in_maintenance:
            set_maintenance('enable')
            maintenance_changed = True
        run(['docker', 'stop', '--time', '20', container], timeout=30)
        fault_injected = True
        print(f'已停止: {container}')
        time.sleep(2)
        run(['docker', 'start', container], timeout=30)
        wait_until(lambda: container_healthy(container), container)
        wait_until(lambda: verify_target(target) is None, f'{target} 功能', timeout=60)
        wait_until(apps_healthy, '七个业务服务')
        after = data_snapshot()
        if after != before:
            raise RuntimeError(f'演练前后业务数据数量变化: {before} -> {after}')
        succeeded = True
        print(f'{target} 停止与恢复演练通过，业务数据基线一致: {after}')
    finally:
        if maintenance_changed and (succeeded or not fault_injected):
            set_maintenance('disable')
            print('维护模式已恢复为关闭')
        elif maintenance_changed:
            print('恢复未完成，维护模式保持开启，请检查目标容器和业务日志')


def main():
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    parser = argparse.ArgumentParser(description='Smart Product 本地服务停止与恢复演练')
    parser.add_argument('target', choices=TARGETS)
    parser.add_argument('--execute', action='store_true', help='显式允许停止目标容器')
    args = parser.parse_args()
    drill(args.target, args.execute)


if __name__ == '__main__':
    main()
