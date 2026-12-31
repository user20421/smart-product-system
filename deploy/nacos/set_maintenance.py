import argparse
import os
import urllib.parse
import urllib.request


def nacos_address():
    address = os.environ.get('NACOS_SERVER_ADDR', '127.0.0.1:8848')
    return address if address.startswith('http') else 'http://' + address


def parameters():
    values = {}
    namespace = os.environ.get('NACOS_NAMESPACE')
    if namespace:
        values['tenant'] = namespace
    if os.environ.get('NACOS_USERNAME'):
        values['username'] = os.environ['NACOS_USERNAME']
        values['password'] = os.environ.get('NACOS_PASSWORD', '')
    return values


def request(path, method='GET', values=None):
    query = parameters()
    if values:
        query.update(values)
    request = urllib.request.Request(
        nacos_address() + path,
        data=urllib.parse.urlencode(query).encode() if method == 'POST' else None,
        method=method,
    )
    if method == 'GET':
        request = urllib.request.Request(nacos_address() + path + '?' + urllib.parse.urlencode(query), method=method)
    with urllib.request.urlopen(request, timeout=15) as response:
        return response.read().decode('utf-8')


def maintenance_content(content, enabled):
    lines = content.splitlines()
    updated = []
    in_maintenance = False
    found = False
    for line in lines:
        if line and not line[0].isspace():
            in_maintenance = line == 'maintenance:'
        if in_maintenance and line.strip().startswith('enabled:'):
            updated.append(f'  enabled: {str(enabled).lower()}')
            found = True
            in_maintenance = False
        else:
            updated.append(line)
    if not found:
        if updated and updated[-1].strip():
            updated.append('')
        updated.extend(['maintenance:', f'  enabled: {str(enabled).lower()}'])
    return '\n'.join(updated) + '\n'


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('action', choices=['enable', 'disable'])
    args = parser.parse_args()
    content = request('/nacos/v1/cs/configs', values={'dataId': 'gateway.yaml', 'group': 'DEFAULT_GROUP'})
    updated = maintenance_content(content, args.action == 'enable')
    request('/nacos/v1/cs/configs', 'POST', {
        'dataId': 'gateway.yaml',
        'group': 'DEFAULT_GROUP',
        'content': updated,
        'type': 'yaml',
    })
    print(f'Maintenance mode {args.action}d: {updated.strip()}')


if __name__ == '__main__':
    main()
