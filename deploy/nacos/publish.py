import argparse
import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def publish(server, namespace, group, data_id, content, content_type, auth_fields):
    fields = {
        'dataId': data_id,
        'group': group,
        'content': content,
        'type': content_type,
        **auth_fields,
    }
    if namespace:
        fields['tenant'] = namespace
    request = urllib.request.Request(
        server + '/nacos/v1/cs/configs',
        data=urllib.parse.urlencode(fields).encode('utf-8'),
        headers={'Content-Type': 'application/x-www-form-urlencoded'},
        method='POST',
    )
    try:
        with urllib.request.urlopen(request, timeout=5) as response:
            result = response.read().decode('utf-8').strip()
    except urllib.error.HTTPError as error:
        raise RuntimeError(f'发布 {data_id} 失败：{error.code} {error.read().decode("utf-8")}') from error
    if result.lower() != 'true':
        raise RuntimeError(f'发布 {data_id} 失败：{result}')
    print(f'已发布 {group} / {data_id}')


def nacos_auth_fields(console, username, password):
    if not username or not password:
        return {}
    request = urllib.request.Request(
        console + '/v3/auth/user/login',
        data=urllib.parse.urlencode({'username': username, 'password': password}).encode('utf-8'),
        headers={'Content-Type': 'application/x-www-form-urlencoded'},
        method='POST',
    )
    with urllib.request.urlopen(request, timeout=10) as response:
        body = json.load(response)
    if not body.get('accessToken'):
        raise RuntimeError('Nacos 登录未返回访问令牌')
    return {'accessToken': body['accessToken']}


def ensure_namespace(console, namespace, auth_fields):
    query = urllib.parse.urlencode(auth_fields)
    with urllib.request.urlopen(console + '/v2/console/namespace/list?' + query, timeout=10) as response:
        namespaces = json.load(response).get('data', [])
    if any(item.get('namespace') == namespace for item in namespaces):
        return
    fields = {'namespaceId': namespace, 'namespaceName': namespace, 'namespaceDesc': 'Smart Product', **auth_fields}
    request = urllib.request.Request(
        console + '/v2/console/namespace?' + urllib.parse.urlencode(fields),
        data=b'',
        method='POST',
    )
    with urllib.request.urlopen(request, timeout=10) as response:
        result = response.read().decode('utf-8').strip()
    try:
        created = json.loads(result).get('data') is True
    except json.JSONDecodeError:
        created = result.lower() == 'true'
    if not created:
        raise RuntimeError(f'创建 Nacos 命名空间失败：{namespace}')
    print(f'已创建命名空间 {namespace}')


def main():
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    parser = argparse.ArgumentParser(description='发布 Smart Product 非敏感 Nacos 配置')
    parser.add_argument('--profile', choices=['local', 'prod'], default='local')
    args = parser.parse_args()
    namespace = os.environ.get('NACOS_NAMESPACE', '')
    if args.profile == 'prod' and not namespace:
        parser.error('prod 发布必须设置 NACOS_NAMESPACE')
    server = os.environ.get('NACOS_SERVER_ADDR', '127.0.0.1:8848').rstrip('/')
    if not server.startswith(('http://', 'https://')):
        server = 'http://' + server
    username = os.environ.get('NACOS_USERNAME')
    password = os.environ.get('NACOS_PASSWORD')
    console = os.environ.get('NACOS_CONSOLE_URL', 'http://127.0.0.1:18080').rstrip('/')
    auth_fields = nacos_auth_fields(console, username, password)
    if args.profile == 'prod':
        ensure_namespace(console, namespace, auth_fields)

    config_dir = ROOT / 'deploy' / 'nacos' / 'config' / args.profile
    for path in sorted(config_dir.glob('*.yaml')):
        publish(
            server, namespace, os.environ.get('NACOS_CONFIG_GROUP', 'DEFAULT_GROUP'),
            path.name, path.read_text(encoding='utf-8'), 'yaml', auth_fields
        )
    for path in sorted((ROOT / 'deploy' / 'sentinel' / 'rules').glob('*.json')):
        json.loads(path.read_text(encoding='utf-8'))
        publish(server, namespace, 'SENTINEL_GROUP', path.name, path.read_text(encoding='utf-8'), 'json', auth_fields)


if __name__ == '__main__':
    main()
