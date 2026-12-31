import argparse
import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.request
import uuid
from pathlib import Path

LOAD_DIR = Path(__file__).resolve().parent
PROJECT_ROOT = LOAD_DIR.parents[1]
WORK_DIR = LOAD_DIR / 'work'
RESULTS_DIR = LOAD_DIR / 'results'
BASE_URL = 'http://127.0.0.1:8080'
SPU_ID = 990000
SKU_ID = 990001
STOCK_ID = 990001
INITIAL_AVAILABLE = 100000
PASSWORD = 'LoadTest@123456'
K6_IMAGE = os.environ.get('K6_IMAGE', 'docker.m.daocloud.io/grafana/k6:2.4.0')


def sql(statement, query=False):
    result = subprocess.run([
        'docker', 'exec', 'smart-product-mysql', 'mysql', '-uroot', '-pRoot@123456',
        '--batch', '--raw', '-e', statement,
    ], check=True, capture_output=True, text=True, encoding='utf-8', errors='replace')
    return result.stdout.splitlines()[1:] if query else []


def api(path, method='GET', payload=None, token=None):
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    data = json.dumps(payload).encode('utf-8') if payload is not None else None
    for attempt in range(30):
        request = urllib.request.Request(BASE_URL + path, data=data, headers=headers, method=method)
        try:
            with urllib.request.urlopen(request, timeout=30) as response:
                result = json.load(response)
        except urllib.error.HTTPError as error:
            if error.code == 429 and attempt < 29:
                error.read()
                error.close()
                time.sleep(0.25)
                continue
            raise RuntimeError(f'{method} {path}: {error.code} {error.read().decode("utf-8")}') from error
        if result.get('code') != 'SUCCESS':
            raise RuntimeError(f'{method} {path}: {result}')
        return result.get('data')
    raise RuntimeError(f'{method} {path}: 请求重试次数已用尽')


def save_state(state):
    WORK_DIR.mkdir(parents=True, exist_ok=True)
    path = WORK_DIR / f'{state["runId"]}.json'
    temporary = path.with_suffix('.tmp')
    temporary.write_text(json.dumps(state, ensure_ascii=False), encoding='utf-8')
    os.replace(temporary, path)


def create_fixture(run_id, user_count):
    existing = sql(
        f'SELECT COUNT(*) FROM smart_product_catalog.product_spu WHERE id = {SPU_ID} OR spu_no = \'LOAD-SPU\';',
        query=True,
    )[0]
    if existing != '0':
        raise RuntimeError('压测商品已存在，请先清理上次压测数据')
    sql(f"""
        INSERT INTO smart_product_catalog.product_spu (
            id, spu_no, category_id, brand_id, name, sub_title, main_image, detail_html,
            status, published_at, created_at, created_by, updated_at, updated_by, version, deleted
        ) VALUES (
            {SPU_ID}, 'LOAD-SPU', 1110, 200, '压测专用手机', '仅用于并发验证', NULL,
            '<p>压测专用商品</p>', 'ON_SHELF', NOW(6), NOW(6), 0, NOW(6), 0, 0, 0
        );
        INSERT INTO smart_product_catalog.product_sku (
            id, spu_id, sku_no, sku_name, spec_fingerprint, price, market_price, barcode,
            image_url, status, created_at, created_by, updated_at, updated_by, version, deleted
        ) VALUES (
            {SKU_ID}, {SPU_ID}, 'LOAD-SKU', '压测专用手机 标准版', SHA2('压测规格', 256),
            100.00, 120.00, 'LOAD-BARCODE', NULL, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0
        );
        INSERT INTO smart_product_catalog.product_sku_spec (id, sku_id, spec_name, spec_value, sort)
        VALUES ({SKU_ID}, {SKU_ID}, '版本', '标准版', 1);
        INSERT INTO smart_product_inventory.inventory_stock (
            id, warehouse_id, sku_id, available_qty, locked_qty,
            created_at, created_by, updated_at, updated_by, version, deleted
        ) VALUES ({STOCK_ID}, 1, {SKU_ID}, {INITIAL_AVAILABLE}, 0, NOW(6), 0, NOW(6), 0, 0, 0);
    """)
    state = {
        'runId': run_id,
        'spuId': SPU_ID,
        'skuId': SKU_ID,
        'stockId': STOCK_ID,
        'initialAvailable': INITIAL_AVAILABLE,
        'initialLocked': 0,
        'users': [],
    }
    save_state(state)
    phone_base = time.time_ns() % 100000000
    try:
        for index in range(user_count):
            username = f'{run_id}_{index}'
            phone = f'147{(phone_base + index) % 100000000:08d}'
            member = api('/api/member/auth/register', 'POST', {
                'username': username,
                'phone': phone,
                'nickname': '压测用户',
                'password': PASSWORD,
                'confirmPassword': PASSWORD,
            })
            member_id = int(member['user']['id'])
            address = api('/api/member/addresses', 'POST', {
                'receiverName': '压测用户',
                'receiverPhone': phone,
                'province': '浙江省',
                'city': '杭州市',
                'district': '西湖区',
                'detail': '压测专用地址',
                'isDefault': True,
            }, member['accessToken'])
            state['users'].append({
                'username': username,
                'memberId': member_id,
                'addressId': str(address['id']),
                'token': member['accessToken'],
            })
            save_state(state)
            if (index + 1) % 10 == 0:
                print(f'已准备 {index + 1}/{user_count} 个临时会员', flush=True)
    except Exception:
        cleanup(state)
        raise
    return state


def member_ids(state):
    return ','.join(str(user['memberId']) for user in state['users'])


def verify(state):
    run_id = state['runId']
    prefix = run_id.replace("'", "''") + '-%'
    order_rows = sql(
        'SELECT status, COUNT(*), COALESCE(SUM(total_quantity), 0) '
        f'FROM smart_product_order.order_info WHERE request_no LIKE \'{prefix}\' GROUP BY status;',
        query=True,
    )
    statuses = {
        row.split('\t')[0]: {'count': int(row.split('\t')[1]), 'quantity': int(row.split('\t')[2])}
        for row in order_rows
    }
    ids = member_ids(state)
    if not ids:
        raise RuntimeError('没有可用于验证的临时会员')
    flow_rows = sql(
        'SELECT operation_type, COUNT(*), COALESCE(SUM(change_qty), 0) '
        f'FROM smart_product_inventory.inventory_flow WHERE operator_id IN ({ids}) GROUP BY operation_type;',
        query=True,
    )
    flows = {
        row.split('\t')[0]: {'count': int(row.split('\t')[1]), 'quantity': int(row.split('\t')[2])}
        for row in flow_rows
    }
    member_order_counts = sql(
        'SELECT COUNT(DISTINCT member_id), COUNT(*), MAX(total_quantity) '
        f'FROM smart_product_order.order_info WHERE request_no LIKE \'{prefix}\';',
        query=True,
    )[0].split('\t')
    payment = sql(
        'SELECT COUNT(*), COALESCE(SUM(o.total_quantity), 0) '
        'FROM smart_product_order.payment_record p '
        'JOIN smart_product_order.order_info o ON o.id = p.order_id '
        f'WHERE o.request_no LIKE \'{prefix}\';',
        query=True,
    )[0].split('\t')
    stock_row = sql(
        'SELECT available_qty, locked_qty FROM smart_product_inventory.inventory_stock '
        f'WHERE id = {state["stockId"]};',
        query=True,
    )[0].split('\t')
    stock = {'available': int(stock_row[0]), 'locked': int(stock_row[1])}
    paid_quantity = int(payment[1])
    created_quantity = sum(item['quantity'] for item in statuses.values())
    reserved_quantity = -flows.get('RESERVE', {'quantity': 0})['quantity']
    deducted_quantity = -flows.get('DEDUCT', {'quantity': 0})['quantity']
    locked_quantity = sum(
        item['quantity'] for status, item in statuses.items()
        if status in {'PENDING_PAYMENT', 'PAYING', 'CANCELLING'}
    )
    expected_stock = {
        'available': state['initialAvailable'] - paid_quantity,
        'locked': state['initialLocked'] + locked_quantity,
    }
    paid_statuses = {'PAID', 'SHIPPED', 'COMPLETED'}
    paid_orders = sum(item['count'] for status, item in statuses.items() if status in paid_statuses)
    result = {
        'membersWithOrders': int(member_order_counts[0]),
        'maxQuantityInOneOrder': int(member_order_counts[2]) if member_order_counts[1] != '0' else 0,
        'ordersByStatus': statuses,
        'paidOrders': paid_orders,
        'paidQuantity': paid_quantity,
        'reservedQuantity': reserved_quantity,
        'deductedQuantity': deducted_quantity,
        'stockAfterTest': stock,
        'expectedStock': expected_stock,
        'flows': flows,
    }
    assert int(payment[0]) == paid_orders, result
    if member_order_counts[1] != '0':
        assert int(member_order_counts[2]) == 1, result
    assert reserved_quantity == created_quantity, result
    assert deducted_quantity == paid_quantity, result
    assert stock == expected_stock, result
    assert stock['available'] >= 0 and stock['locked'] >= 0, result
    return result


def evict_fixture_promotions():
    scan = subprocess.run([
        'docker', 'exec', 'smart-product-redis', 'redis-cli', '--no-auth-warning',
        '-a', 'Redis@123456', '--scan', '--pattern', 'promotion:window:*',
    ], check=True, capture_output=True, text=True, encoding='utf-8', errors='replace')
    for key in scan.stdout.splitlines():
        value = subprocess.run([
            'docker', 'exec', 'smart-product-redis', 'redis-cli', '--no-auth-warning',
            '-a', 'Redis@123456', 'GET', key,
        ], check=True, capture_output=True, text=True, encoding='utf-8', errors='replace').stdout
        if str(SPU_ID) in value:
            subprocess.run([
                'docker', 'exec', 'smart-product-redis', 'redis-cli', '--no-auth-warning',
                '-a', 'Redis@123456', 'DEL', key,
            ], check=True, capture_output=True)


def batches(values, size=200):
    for start in range(0, len(values), size):
        yield values[start:start + size]


def cleanup(state):
    run_id = state['runId']
    for user in state['users']:
        try:
            api('/api/member/auth/logout', 'POST', token=user['token'])
        except Exception:
            pass
    prefix = run_id.replace("'", "''") + '-%'
    order_rows = sql(
        f'SELECT id, order_no FROM smart_product_order.order_info WHERE request_no LIKE \'{prefix}\';',
        query=True,
    )
    order_ids = [row.split('\t')[0] for row in order_rows]
    for batch in batches(order_ids):
        ids = ','.join(batch)
        sql(f'DELETE FROM smart_product_order.payment_record WHERE order_id IN ({ids});'
            f'DELETE FROM smart_product_order.order_item WHERE order_id IN ({ids});'
            f'DELETE FROM smart_product_order.order_info WHERE id IN ({ids});')
    for user_batch in batches(state['users'], size=100):
        ids = ','.join(str(user['memberId']) for user in user_batch)
        sql(f'DELETE FROM smart_product_inventory.inventory_flow WHERE operator_id IN ({ids});'
            f'DELETE FROM smart_product_order.cart_item WHERE member_id IN ({ids});'
            f'DELETE FROM smart_product_system.member_address WHERE member_id IN ({ids});'
            f'DELETE FROM smart_product_system.member_user WHERE id IN ({ids});')
    sql(f'DELETE FROM smart_product_inventory.inventory_stock WHERE id = {state["stockId"]};'
        f'DELETE FROM smart_product_catalog.product_sku_spec WHERE sku_id = {state["skuId"]};'
        f'DELETE FROM smart_product_catalog.product_sku WHERE id = {state["skuId"]};'
        f'DELETE FROM smart_product_catalog.product_spu WHERE id = {state["spuId"]};')
    evict_fixture_promotions()
    state_path = WORK_DIR / f'{run_id}.json'
    if state_path.exists():
        state_path.unlink()


def metric(summary, name, field='rate'):
    metric_data = summary.get('metrics', {}).get(name, {})
    values = metric_data.get('values', metric_data)
    if field == 'rate' and 'value' in values:
        return values['value']
    return values.get(field)


def run_cursor(rounds):
    RESULTS_DIR.mkdir(parents=True, exist_ok=True)
    for round_number in range(1, rounds + 1):
        run_id = f'cursor{int(time.time())}{uuid.uuid4().hex[:4]}-round{round_number}'
        result_path = RESULTS_DIR / f'{run_id}.json'
        environment = os.environ.copy()
        environment.update({
            'MSYS_NO_PATHCONV': '1',
            'BASE_URL': 'http://host.docker.internal:8080',
            'CURSOR_VUS': '40',
            'CURSOR_ITERATIONS': '50',
        })
        command = [
            'docker', 'run', '--rm', '--add-host', 'host.docker.internal:host-gateway',
            '-v', f'{LOAD_DIR.as_posix()}:/scripts:ro',
            '-v', f'{RESULTS_DIR.as_posix()}:/out',
            '-e', 'BASE_URL=http://host.docker.internal:8080',
            '-e', 'CURSOR_VUS=40',
            '-e', 'CURSOR_ITERATIONS=50',
            K6_IMAGE, 'run', f'--summary-export=/out/{run_id}.json',
            '--summary-trend-stats=avg,min,med,max,p(90),p(95),p(99)',
            '/scripts/cursor.js',
        ]
        completed = subprocess.run(
            command, cwd=PROJECT_ROOT, env=environment,
            stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
            text=True, encoding='utf-8', errors='replace',
        )
        if completed.returncode != 0:
            print(completed.stdout)
            raise RuntimeError(f'第 {round_number} 轮游标压测失败，退出码 {completed.returncode}')
        summary = json.loads(result_path.read_text(encoding='utf-8'))
        record = {
            'round': round_number,
            'requests': metric(summary, 'http_reqs', 'count'),
            'throughput': round(metric(summary, 'http_reqs', 'rate'), 2),
            'p95Ms': round(metric(summary, 'http_req_duration', 'p(95)'), 2),
            'errorRate': metric(summary, 'http_req_failed', 'rate'),
            'checkRate': metric(summary, 'checks', 'rate'),
        }
        print(json.dumps(record, ensure_ascii=False), flush=True)
        if record['requests'] != 2000 or record['errorRate'] != 0 or record['checkRate'] != 1:
            print(completed.stdout)
            raise RuntimeError(f'第 {round_number} 轮请求数或成功率校验失败')
    print(f'{rounds} 轮 40 用户、2000 请求/轮压测全部通过', flush=True)


def run(mode, user_count):
    run_id = f'load{int(time.time())}{uuid.uuid4().hex[:4]}'
    if mode == 'smoke':
        stages = [{'duration': '5s', 'target': 2}, {'duration': '5s', 'target': 2}]
    else:
        peak_rate = 18 if mode == 'sentinel' else 20
        stages = [
            {'duration': '15s', 'target': 5},
            {'duration': '20s', 'target': 10},
            {'duration': '20s', 'target': peak_rate},
            {'duration': '15s', 'target': peak_rate},
        ]
    if os.environ.get('LOAD_STAGES'):
        stages = json.loads(os.environ['LOAD_STAGES'])
    RESULTS_DIR.mkdir(parents=True, exist_ok=True)
    state = create_fixture(run_id, user_count)
    result_path = RESULTS_DIR / f'{run_id}.json'
    environment = os.environ.copy()
    environment.update({
        'MSYS_NO_PATHCONV': '1',
        'RUN_ID': run_id,
        'BASE_URL': 'http://host.docker.internal:8080',
        'FIXTURE': f'/scripts/work/{run_id}.json',
        'STAGES': json.dumps(stages),
        'PRE_ALLOCATED_VUS': '4' if mode == 'smoke' else '50',
        'MAX_VUS': '8' if mode == 'smoke' else '100',
        'ENABLE_AUTH': 'true' if mode == 'sentinel' else 'false',
    })
    command = [
        'docker', 'run', '--rm', '--add-host', 'host.docker.internal:host-gateway',
        '-v', f'{LOAD_DIR.as_posix()}:/scripts:ro',
        '-v', f'{RESULTS_DIR.as_posix()}:/out',
        '-e', f'RUN_ID={run_id}',
        '-e', 'BASE_URL=http://host.docker.internal:8080',
        '-e', f'FIXTURE=/scripts/work/{run_id}.json',
        '-e', f'STAGES={json.dumps(stages)}',
        '-e', f'PRE_ALLOCATED_VUS={environment["PRE_ALLOCATED_VUS"]}',
        '-e', f'MAX_VUS={environment["MAX_VUS"]}',
        '-e', f'ENABLE_AUTH={environment["ENABLE_AUTH"]}',
        K6_IMAGE, 'run',
        f'--summary-export=/out/{run_id}.json',
        '--summary-trend-stats=avg,min,med,max,p(90),p(95),p(99)',
        *(['--verbose'] if os.environ.get('LOAD_VERBOSE') == 'true' else []),
        '/scripts/commerce.js',
    ]
    try:
        completed = subprocess.run(
            command, cwd=PROJECT_ROOT, env=environment,
            stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
            text=True, encoding='utf-8', errors='replace',
        )
        (RESULTS_DIR / f'{run_id}.log').write_text(completed.stdout, encoding='utf-8')
        print(completed.stdout)
        if not result_path.exists():
            raise RuntimeError('k6 未生成结果文件')
        summary = json.loads(result_path.read_text(encoding='utf-8'))
        verification = verify(state)
        analysis = {
            'runId': run_id,
            'mode': mode,
            'stages': stages,
            'requests': metric(summary, 'http_reqs', 'count'),
            'httpRequestsPerSecond': metric(summary, 'http_reqs', 'rate'),
            'droppedIterations': metric(summary, 'dropped_iterations', 'count'),
            'missingUser': metric(summary, 'missing_user', 'count'),
            'iterations': metric(summary, 'iterations', 'count'),
            'commerceFailureRate': metric(summary, 'http_req_failed{scenario:commerce}'),
            'commerceCheckRate': metric(summary, 'checks{scenario:commerce}'),
            'requestDurationAvgMs': metric(summary, 'http_req_duration', 'avg'),
            'requestDurationP95Ms': metric(summary, 'http_req_duration', 'p(95)'),
            'requestDurationP99Ms': metric(summary, 'http_req_duration', 'p(99)'),
            'ordersCreated': metric(summary, 'orders_created', 'count'),
            'ordersPaid': metric(summary, 'orders_paid', 'count'),
            'authRateLimited': metric(summary, 'auth_rate_limited', 'count'),
            'authUnexpected': metric(summary, 'auth_unexpected', 'count'),
            'orderCreateErrorDetails': {
                name: metric(summary, name, 'count')
                for name in summary.get('metrics', {}) if name.startswith('order_create_errors{')
            },
            'verification': verification,
        }
        (RESULTS_DIR / f'{run_id}-analysis.json').write_text(
            json.dumps(analysis, ensure_ascii=False, indent=2), encoding='utf-8'
        )
        print(json.dumps(analysis, ensure_ascii=False, indent=2))
        if completed.returncode != 0:
            raise RuntimeError(f'k6 阈值校验失败，退出码 {completed.returncode}')
    finally:
        cleanup(state)
        print('压测会员、订单、支付、库存流水及专用商品已清理', flush=True)


def main():
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    sys.stderr.reconfigure(encoding='utf-8', errors='replace')
    parser = argparse.ArgumentParser()
    parser.add_argument('mode', choices=['smoke', 'baseline', 'sentinel', 'cursor', 'cleanup'])
    parser.add_argument('--users', type=int)
    parser.add_argument('--rounds', type=int, default=3)
    args = parser.parse_args()
    if args.mode == 'cursor':
        if args.rounds < 1 or args.rounds > 10:
            raise ValueError('游标压测轮数需在 1 到 10 之间')
        run_cursor(args.rounds)
        return
    if args.mode == 'cleanup':
        paths = sorted(WORK_DIR.glob('load*.json'))
        if not paths:
            print('没有待清理的压测数据')
            return
        for path in paths:
            cleanup(json.loads(path.read_text(encoding='utf-8')))
            print(f'已清理 {path.stem} 的压测数据')
        return
    user_count = args.users or (8 if args.mode == 'smoke' else (200 if args.mode == 'sentinel' else 100))
    if user_count < 1 or user_count > 500:
        raise ValueError('临时会员数量需在 1 到 500 之间')
    run(args.mode, user_count)


if __name__ == '__main__':
    main()
