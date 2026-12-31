import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request


def address():
    value = os.environ.get('NACOS_SERVER_ADDR', '127.0.0.1:8848').rstrip('/')
    return value if value.startswith(('http://', 'https://')) else 'http://' + value


def post(path, fields):
    request = urllib.request.Request(
        address() + path,
        data=urllib.parse.urlencode(fields).encode('utf-8'),
        headers={'Content-Type': 'application/x-www-form-urlencoded'},
        method='POST',
    )
    try:
        with urllib.request.urlopen(request, timeout=10) as response:
            return response.status, json.load(response)
    except urllib.error.HTTPError as error:
        body = error.read().decode('utf-8', errors='replace')
        try:
            return error.code, json.loads(body)
        except json.JSONDecodeError:
            return error.code, {'message': body}


def login(username, password):
    status, body = post('/nacos/v3/auth/user/login', {'username': username, 'password': password})
    return status == 200 and bool(body.get('accessToken'))


def main():
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    username = os.environ.get('NACOS_USERNAME', 'nacos')
    password = os.environ.get('NACOS_PASSWORD')
    if not password:
        raise SystemExit('NACOS_PASSWORD is required')
    initialize = os.environ.get('NACOS_INIT_ADMIN', 'true').lower() == 'true'
    deadline = time.monotonic() + 90
    while True:
        if login(username, password):
            print(f'Nacos 鉴权已就绪: {username}')
            return
        if not initialize:
            raise SystemExit('Nacos 登录失败，且未允许初始化管理员')
        if time.monotonic() >= deadline:
            raise SystemExit('Nacos 管理员初始化或登录超时')
        status, body = post('/nacos/v3/auth/user/admin', {'password': password})
        if status == 200 and login(username, password):
            print(f'Nacos 管理员初始化并验证完成: {username}')
            return
        time.sleep(2)


if __name__ == '__main__':
    main()
