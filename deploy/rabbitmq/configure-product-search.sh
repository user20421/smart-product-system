#!/usr/bin/env bash
set -euo pipefail

container="${RABBITMQ_CONTAINER:-smart-product-rabbitmq}"
vhost="${RABBITMQ_VHOST:-smart-product}"
management_uri="${RABBITMQ_MANAGEMENT_URI:-http://127.0.0.1:15672}"
username="${RABBITMQ_USER:-smart_admin}"
password="${RABBITMQ_PASSWORD:-Rabbit@123456}"

python - "$management_uri" "$vhost" "$username" "$password" <<'PY'
import base64
import json
import sys
import urllib.error
import urllib.parse
import urllib.request

base, vhost, username, password = sys.argv[1:]
queue = 'product.search.queue'
url = f"{base}/api/queues/{urllib.parse.quote(vhost, safe='')}/{urllib.parse.quote(queue, safe='')}"
request = urllib.request.Request(url)
request.add_header('Authorization', 'Basic ' + base64.b64encode(f'{username}:{password}'.encode()).decode())
try:
    with urllib.request.urlopen(request, timeout=10) as response:
        state = json.load(response)
except urllib.error.HTTPError as error:
    if error.code != 404:
        raise
    state = None
if state is not None:
    arguments = state.get('arguments', {})
    if 'x-dead-letter-exchange' not in arguments:
        if state.get('messages', 0) != 0:
            raise SystemExit('旧商品搜索队列仍有消息，请先消费或补偿，不能删除')
        delete = urllib.request.Request(url, method='DELETE')
        delete.add_header('Authorization', request.get_header('Authorization'))
        with urllib.request.urlopen(delete, timeout=10):
            pass
        print('已删除无消息的旧商品搜索队列，重启商品服务或调用 /api/admin/products/reindex 完成重建')
PY

docker exec "$container" rabbitmqctl set_policy product-search-dead-letter \
    --vhost "$vhost" \
    '^product\.search\.queue$' \
    '{"dead-letter-exchange":"product.search.dead-letter.exchange","dead-letter-routing-key":"product.search.dead-letter"}' \
    --apply-to queues

docker exec "$container" rabbitmqctl list_policies --vhost "$vhost"
