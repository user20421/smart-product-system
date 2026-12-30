import argparse
import base64
import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def publish(server, namespace, group, data_id, content, content_type, auth_header):
    fields = {
        'dataId': data_id,
        'group': group,
        'content': content,
        'type': content_type,
    }
    if namespace:
        fields['tenant'] = namespace
    request = urllib.request.Request(
        server + '/nacos/v1/cs/configs',
        data=urllib.parse.urlencode(fields).encode('utf-8'),
        headers={'Content-Type': 'application/x-www-form-urlencoded', **auth_header},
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
    auth_header = {}
    if username and password:
        credentials = base64.b64encode(f'{username}:{password}'.encode('utf-8')).decode('ascii')
        auth_header['Authorization'] = 'Basic ' + credentials

    config_dir = ROOT / 'deploy' / 'nacos' / 'config' / args.profile
    for path in sorted(config_dir.glob('*.yaml')):
        publish(
            server, namespace, os.environ.get('NACOS_CONFIG_GROUP', 'DEFAULT_GROUP'),
            path.name, path.read_text(encoding='utf-8'), 'yaml', auth_header
        )
    for path in sorted((ROOT / 'deploy' / 'sentinel' / 'rules').glob('*.json')):
        json.loads(path.read_text(encoding='utf-8'))
        publish(server, namespace, 'SENTINEL_GROUP', path.name, path.read_text(encoding='utf-8'), 'json', auth_header)


if __name__ == '__main__':
    main()
