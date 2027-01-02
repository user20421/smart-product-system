import argparse
import os
import subprocess
import sys
from datetime import datetime, timedelta
from decimal import Decimal
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
BACKUP_DIR = Path(__file__).resolve().parent / 'backups'
MYSQL_CONTAINER = os.environ.get('DEV_DATA_MYSQL_CONTAINER', 'smart-product-mysql')
MYSQL_USER = os.environ.get('DEV_DATA_MYSQL_USER', 'root')
MYSQL_PASSWORD = os.environ.get('DEV_DATA_MYSQL_PASSWORD', 'Root@123456')
DATABASES = [
    'smart_product_catalog',
    'smart_product_system',
    'smart_product_inventory',
    'smart_product_order',
]
MEMBER_BASE = 1_010_000_000_000
PRODUCT_BASE = 1_100_000_000_000
SKU_BASE = 1_110_000_000_000
STOCK_BASE = 1_120_000_000_000
FLOW_BASE = 1_130_000_000_000
ORDER_BASE = 1_200_000_000_000
ORDER_ITEM_BASE = 1_210_000_000_000
PAYMENT_BASE = 1_220_000_000_000
AFTER_SALE_BASE = 1_230_000_000_000
AFTER_SALE_ITEM_BASE = 1_240_000_000_000
REFUND_BASE = 1_250_000_000_000
SPEC_BASE = 1_260_000_000_000
MAX_PRODUCTS = 20_000
MAX_ORDERS = 50_000
MAX_MEMBERS = 500
BASE_TIME = datetime(2026, 1, 1, 8, 0, 0)
PASSWORD_HASH = '$2a$10$EMRpbsMCrk71H4FaAebUBeMK3JcpiqbuyS0dyjQhvw5RK0lAtzNg2'
CATEGORIES = [1110, 1210, 1310, 2110, 3110]
BRANDS = [100, 200, 300, 400, 500, 600, 700, 800, 900, 1000]
BRAND_NAMES = ['苹果', '华为', '小米', '戴尔', '联想', '索尼', '膳魔师', '乐扣乐扣', '耐克', '迪卡侬']
PRODUCT_TYPES = ['智能手机', '轻薄笔记本', '无线耳机', '保温杯', '健身器材']


def mysql(statement, query=False):
    command = [
        'docker', 'exec', '-i', '-e', f'MYSQL_PWD={MYSQL_PASSWORD}', MYSQL_CONTAINER,
        'mysql', f'-u{MYSQL_USER}', '--default-character-set=utf8mb4', '--batch', '--raw',
    ]
    try:
        if query:
            command.append('--skip-column-names')
        result = subprocess.run(
            command, check=True, capture_output=True, text=True, encoding='utf-8', input=statement
        )
        return [line.split('\t') for line in result.stdout.splitlines()] if query else []
    except subprocess.CalledProcessError as error:
        raise RuntimeError(error.stderr.strip() or str(error)) from error


def quote(value):
    return "'" + str(value).replace('\\', '\\\\').replace("'", "''") + "'"


def nullable(value):
    return 'NULL' if value is None else quote(value)


def time_text(value):
    return value.strftime('%Y-%m-%d %H:%M:%S.%f')


class Writer:
    def __init__(self, database, table, columns, batch_size=250, parents=None):
        self.database = database
        self.table = table
        self.columns = columns
        self.batch_size = batch_size
        self.parents = parents or []
        self.rows = []
        self.count = 0

    def add(self, values):
        self.rows.append('(' + ','.join(str(value) for value in values) + ')')
        if len(self.rows) >= self.batch_size:
            self.flush()

    def flush(self):
        if not self.rows:
            return
        for parent in self.parents:
            parent.flush()
        statement = (
            f'USE {self.database}; INSERT INTO {self.table} ({",".join(self.columns)}) VALUES\n'
            + ',\n'.join(self.rows)
            + ';'
        )
        mysql(statement)
        self.count += len(self.rows)
        self.rows.clear()

    def close(self):
        self.flush()


def backup():
    BACKUP_DIR.mkdir(parents=True, exist_ok=True)
    path = BACKUP_DIR / ('pre-dev-data-' + datetime.now().strftime('%Y%m%d-%H%M%S') + '.sql')
    command = [
        'docker', 'exec', '-e', f'MYSQL_PWD={MYSQL_PASSWORD}', MYSQL_CONTAINER,
        'mysqldump', f'-u{MYSQL_USER}', '--single-transaction', '--routines', '--triggers',
        '--default-character-set=utf8mb4', '--databases', *DATABASES,
    ]
    with path.open('w', encoding='utf-8', newline='\n') as output:
        subprocess.run(command, check=True, stdout=output)
    print(f'备份完成：{path}')


def cleanup():
    statements = [
        "USE smart_product_order;"
        " DELETE FROM refund_record WHERE refund_no LIKE 'DEVF-%';"
        f" DELETE FROM after_sale_item WHERE id BETWEEN {AFTER_SALE_ITEM_BASE} AND {AFTER_SALE_ITEM_BASE + MAX_ORDERS};"
        " DELETE FROM after_sale WHERE request_no LIKE 'DEV-A-%';"
        " DELETE FROM payment_record WHERE request_no LIKE 'DEV-P-%';"
        f" DELETE FROM order_item WHERE id BETWEEN {ORDER_ITEM_BASE} AND {ORDER_ITEM_BASE + MAX_ORDERS};"
        " DELETE FROM order_info WHERE request_no LIKE 'DEV-R-%';"
        f" DELETE FROM cart_item WHERE member_id BETWEEN {MEMBER_BASE} AND {MEMBER_BASE + MAX_MEMBERS};",
        "USE smart_product_inventory; DELETE FROM inventory_flow WHERE request_no LIKE 'DEV-%';"
        f" DELETE FROM inventory_stock WHERE id BETWEEN {STOCK_BASE} AND {STOCK_BASE + MAX_PRODUCTS};",
        "USE smart_product_catalog;"
        " DELETE FROM product_outbox WHERE CAST(aggregate_id AS UNSIGNED) BETWEEN"
        f" {PRODUCT_BASE} AND {PRODUCT_BASE + MAX_PRODUCTS};"
        f" DELETE FROM product_sku_spec WHERE sku_id BETWEEN {SKU_BASE} AND {SKU_BASE + MAX_PRODUCTS};"
        f" DELETE FROM product_sku WHERE id BETWEEN {SKU_BASE} AND {SKU_BASE + MAX_PRODUCTS};"
        f" DELETE FROM product_spu WHERE id BETWEEN {PRODUCT_BASE} AND {PRODUCT_BASE + MAX_PRODUCTS};",
        f"USE smart_product_system; DELETE FROM member_address WHERE member_id BETWEEN {MEMBER_BASE} AND {MEMBER_BASE + MAX_MEMBERS};"
        f" DELETE FROM member_user WHERE id BETWEEN {MEMBER_BASE} AND {MEMBER_BASE + MAX_MEMBERS};",
    ]
    for statement in statements:
        mysql(statement)
    print('旧 DEV 数据已清理')


def seed(product_count, order_count, member_count):
    member_writer = Writer('smart_product_system', 'member_user', [
        'id', 'username', 'phone', 'password_hash', 'nickname', 'status', 'created_at', 'created_by',
        'updated_at', 'updated_by', 'version', 'deleted',
    ])
    address_writer = Writer('smart_product_system', 'member_address', [
        'id', 'member_id', 'receiver_name', 'receiver_phone', 'province', 'city', 'district', 'detail',
        'is_default', 'created_at', 'updated_at', 'version', 'deleted',
    ], parents=[member_writer])
    for index in range(member_count):
        member_id = MEMBER_BASE + index + 1
        created = time_text(BASE_TIME)
        phone = str(13900000001 + index)
        member_writer.add([
            member_id, quote(f'dev_member_{index + 1:03d}'), quote(phone), quote(PASSWORD_HASH),
            quote(f'开发会员{index + 1:03d}'), quote('ENABLED'), quote(created), 0,
            quote(created), 0, 0, 0,
        ])
        address_writer.add([
            member_id, member_id, quote(f'开发会员{index + 1:03d}'), quote(phone), quote('浙江省'),
            quote('杭州市'), quote('西湖区'), quote(f'开发测试路 {index + 1} 号'), 1,
            quote(created), quote(created), 0, 0,
        ])

    product_writer = Writer('smart_product_catalog', 'product_spu', [
        'id', 'spu_no', 'category_id', 'brand_id', 'name', 'sub_title', 'main_image', 'detail_html',
        'status', 'published_at', 'created_at', 'created_by', 'updated_at', 'updated_by', 'version', 'deleted',
    ])
    sku_writer = Writer('smart_product_catalog', 'product_sku', [
        'id', 'spu_id', 'sku_no', 'sku_name', 'spec_fingerprint', 'price', 'market_price', 'barcode',
        'image_url', 'status', 'created_at', 'created_by', 'updated_at', 'updated_by', 'version', 'deleted',
    ], parents=[product_writer])
    spec_writer = Writer(
        'smart_product_catalog', 'product_sku_spec', ['id', 'sku_id', 'spec_name', 'spec_value', 'sort'],
        parents=[sku_writer]
    )
    opening_writer = Writer('smart_product_inventory', 'inventory_flow', [
        'id', 'flow_no', 'request_no', 'warehouse_id', 'sku_id', 'biz_type', 'operation_type',
        'change_qty', 'before_qty', 'after_qty', 'operator_id', 'remark', 'created_at',
    ])
    products = []
    running_stock = {}
    for index in range(product_count):
        product_id = PRODUCT_BASE + index + 1
        sku_id = SKU_BASE + index + 1
        brand_index = index % len(BRANDS)
        type_index = index % len(PRODUCT_TYPES)
        created = BASE_TIME + timedelta(minutes=index // 3)
        status = 'ON_SHELF' if index % 20 > 1 else ('OFF_SHELF' if index % 20 == 0 else 'DRAFT')
        price = Decimal('19.90') + Decimal(index % 2000) * Decimal('1.50')
        name = f'{BRAND_NAMES[brand_index]}{PRODUCT_TYPES[type_index]} 开发款 {index + 1:05d}'
        product_writer.add([
            product_id, quote(f'DEV-SPU-{index + 1:06d}'), CATEGORIES[type_index], BRANDS[brand_index],
            quote(name), quote('开发测试专用商品，支持搜索、分页和交易验证'), 'NULL',
            quote('<p>可重复初始化的开发测试数据。</p>'), quote(status),
            quote(time_text(created)) if status == 'ON_SHELF' else 'NULL', quote(time_text(created)), 0,
            quote(time_text(created)), 0, 0, 0,
        ])
        sku_writer.add([
            sku_id, product_id, quote(f'DEV-SKU-{index + 1:06d}'), quote(name + ' 标准版'),
            quote(f'dev-standard-{index + 1:06d}'.ljust(64, '0')), price, price + Decimal('20.00'),
            quote(f'79{index + 1:010d}'), 'NULL', quote('ENABLED' if status != 'DRAFT' else 'DISABLED'),
            quote(time_text(created)), 0, quote(time_text(created)), 0, 0, 0,
        ])
        spec_writer.add([SPEC_BASE + index + 1, sku_id, quote('版本'), quote('标准版'), 1])
        initial_stock = 1000 + index % 500
        running_stock[sku_id] = initial_stock
        opening_writer.add([
            FLOW_BASE + index + 1, quote(f'DEV-OPEN-{index + 1:06d}'), quote(f'DEV-OPEN-{index + 1:06d}'),
            1, sku_id, quote('DEV_DATA'), quote('INBOUND'), initial_stock, 0, initial_stock, 0,
            quote('开发数据初始库存'), quote(time_text(created)),
        ])
        products.append({'id': product_id, 'sku_id': sku_id, 'name': name, 'price': price})
        if (index + 1) % 2000 == 0:
            print(f'已生成 {index + 1}/{product_count} 个商品', flush=True)

    order_writer = Writer('smart_product_order', 'order_info', [
        'id', 'order_no', 'member_id', 'request_no', 'status', 'total_quantity', 'total_amount',
        'receiver_name', 'receiver_phone', 'province', 'city', 'district', 'detail', 'cancelled_at',
        'paid_at', 'expires_at', 'carrier', 'tracking_no', 'shipped_at', 'received_at', 'created_at',
        'created_by', 'updated_at', 'updated_by', 'version', 'deleted',
    ])
    item_writer = Writer('smart_product_order', 'order_item', [
        'id', 'order_id', 'cart_item_id', 'sku_id', 'spu_id', 'sku_no', 'sku_name', 'specs_json',
        'image_url', 'unit_price', 'quantity', 'line_total', 'created_at',
    ])
    payment_writer = Writer('smart_product_order', 'payment_record', [
        'id', 'payment_no', 'order_id', 'member_id', 'order_no', 'request_no', 'amount', 'channel',
        'status', 'created_at',
    ], parents=[order_writer, item_writer])
    after_sale_writer = Writer('smart_product_order', 'after_sale', [
        'id', 'after_sale_no', 'order_id', 'order_no', 'member_id', 'request_no', 'status', 'reason',
        'total_quantity', 'refund_amount', 'created_at', 'created_by', 'updated_at', 'updated_by',
        'reviewed_at', 'completed_at', 'version', 'deleted',
    ], parents=[order_writer, item_writer])
    after_sale_item_writer = Writer('smart_product_order', 'after_sale_item', [
        'id', 'after_sale_id', 'order_item_id', 'sku_id', 'quantity', 'unit_price', 'refund_amount', 'created_at',
    ], parents=[after_sale_writer])
    refund_writer = Writer('smart_product_order', 'refund_record', [
        'id', 'refund_no', 'after_sale_id', 'amount', 'channel', 'status', 'created_at',
    ], parents=[after_sale_writer])
    stock_writer = Writer('smart_product_inventory', 'inventory_stock', [
        'id', 'warehouse_id', 'sku_id', 'available_qty', 'locked_qty', 'created_at', 'created_by',
        'updated_at', 'updated_by', 'version', 'deleted',
    ])
    flow_writer = Writer('smart_product_inventory', 'inventory_flow', [
        'id', 'flow_no', 'request_no', 'warehouse_id', 'sku_id', 'biz_type', 'operation_type',
        'change_qty', 'before_qty', 'after_qty', 'operator_id', 'remark', 'created_at',
    ])
    flow_id = FLOW_BASE + product_count
    after_sale_count = 0
    completed_after_sales = 0

    def add_flow(order_id, order_no, sku_id, member_id, operation, quantity, created):
        nonlocal flow_id
        flow_id += 1
        before = running_stock[sku_id]
        if operation == 'RESERVE':
            running_stock[sku_id] -= quantity
            change = -quantity
        elif operation in {'RELEASE', 'RESTOCK'}:
            running_stock[sku_id] += quantity
            change = quantity
        else:
            change = -quantity
        after = running_stock[sku_id]
        operation_code = {'RESERVE': 'R', 'DEDUCT': 'D', 'RELEASE': 'L', 'RESTOCK': 'T'}[operation]
        flow_writer.add([
            flow_id, quote(f'DEV-FLOW-{flow_id - FLOW_BASE:07d}'), quote(f'DEV-{operation_code}-{order_id - ORDER_BASE:06d}'),
            1, sku_id, quote('ORDER' if operation != 'RESTOCK' else 'ORDER'), quote(operation), change,
            before, after, member_id, quote(order_no), quote(time_text(created)),
        ])

    for index in range(order_count):
        order_id = ORDER_BASE + index + 1
        order_item_id = ORDER_ITEM_BASE + index + 1
        member_id = MEMBER_BASE + index % member_count + 1
        member_index = member_id - MEMBER_BASE
        product = products[(index * 37) % product_count]
        sku_id = product['sku_id']
        quantity = index % 3 + 1
        total = product['price'] * quantity
        status = 'COMPLETED' if index % 10 < 7 else ('PAID' if index % 10 < 9 else 'CANCELLED')
        created = BASE_TIME + timedelta(days=20, minutes=index // 3)
        paid_at = created + timedelta(minutes=5) if status != 'CANCELLED' else None
        cancelled_at = created + timedelta(minutes=15) if status == 'CANCELLED' else None
        shipped_at = created + timedelta(hours=1) if status == 'COMPLETED' else None
        received_at = created + timedelta(hours=3) if status == 'COMPLETED' else None
        updated_at = received_at or cancelled_at or paid_at or created
        order_no = f'DEVO{index + 1:010d}'
        order_writer.add([
            order_id, quote(order_no), member_id, quote(f'DEV-R-{index + 1:07d}'), quote(status), quantity, total,
            quote(f'开发会员{member_index:03d}'), quote(str(13900000000 + member_index)), quote('浙江省'), quote('杭州市'),
            quote('西湖区'), quote(f'开发测试路 {member_index} 号'), nullable(time_text(cancelled_at) if cancelled_at else None),
            nullable(time_text(paid_at) if paid_at else None), quote(time_text(created + timedelta(minutes=15))),
            quote('顺丰速运') if shipped_at else 'NULL', quote(f'DEVT{index + 1:010d}') if shipped_at else 'NULL',
            nullable(time_text(shipped_at) if shipped_at else None), nullable(time_text(received_at) if received_at else None),
            quote(time_text(created)), member_id, quote(time_text(updated_at)), member_id, 0, 0,
        ])
        item_writer.add([
            order_item_id, order_id, order_item_id, sku_id, product['id'], quote(f'DEV-SKU-{(sku_id - SKU_BASE):06d}'),
            quote(product['name'] + ' 标准版'), quote('[{"name":"版本","value":"标准版"}]'), 'NULL',
            product['price'], quantity, total, quote(time_text(created)),
        ])
        add_flow(order_id, order_no, sku_id, member_id, 'RESERVE', quantity, created)
        if status == 'CANCELLED':
            add_flow(order_id, order_no, sku_id, member_id, 'RELEASE', quantity, cancelled_at)
        else:
            add_flow(order_id, order_no, sku_id, member_id, 'DEDUCT', quantity, paid_at)
            payment_writer.add([
                PAYMENT_BASE + index + 1, quote(f'DEVP{index + 1:010d}'), order_id, member_id, quote(order_no),
                quote(f'DEV-P-{index + 1:07d}'), total, quote('SIMULATED'), quote('SUCCESS'), quote(time_text(paid_at)),
            ])

        if status == 'COMPLETED' and index % 7 == 0:
            after_sale_count += 1
            after_sale_id = AFTER_SALE_BASE + index + 1
            after_sale_no = f'DEVA{index + 1:010d}'
            review_state = 'COMPLETED' if index % 21 == 0 else ('REJECTED' if index % 21 == 7 else 'PENDING')
            refund = product['price']
            after_created = received_at + timedelta(hours=1)
            reviewed_at = after_created + timedelta(minutes=10) if review_state != 'PENDING' else None
            completed_at = after_created + timedelta(minutes=15) if review_state == 'COMPLETED' else None
            after_sale_writer.add([
                after_sale_id, quote(after_sale_no), order_id, quote(order_no), member_id,
                quote(f'DEV-A-{index + 1:07d}'), quote(review_state), quote('开发测试售后申请'), 1, refund,
                quote(time_text(after_created)), member_id, quote(time_text(completed_at or reviewed_at or after_created)),
                member_id, nullable(time_text(reviewed_at) if reviewed_at else None),
                nullable(time_text(completed_at) if completed_at else None), 0, 0,
            ])
            after_sale_item_writer.add([
                AFTER_SALE_ITEM_BASE + index + 1, after_sale_id, order_item_id, sku_id, 1,
                product['price'], refund, quote(time_text(after_created)),
            ])
            if review_state == 'COMPLETED':
                completed_after_sales += 1
                refund_writer.add([
                    REFUND_BASE + index + 1, quote(f'DEVF-{index + 1:07d}'), after_sale_id, refund,
                    quote('SIMULATED'), quote('SUCCESS'), quote(time_text(completed_at)),
                ])
                add_flow(order_id, order_no, sku_id, member_id, 'RESTOCK', 1, completed_at)
        if (index + 1) % 2000 == 0:
            print(f'已生成 {index + 1}/{order_count} 笔订单', flush=True)

    for index, product in enumerate(products):
        sku_id = product['sku_id']
        created = time_text(BASE_TIME + timedelta(days=40))
        stock_writer.add([
            STOCK_BASE + index + 1, 1, sku_id, running_stock[sku_id], 0,
            quote(time_text(BASE_TIME)), 0, quote(created), 0, 0, 0,
        ])

    writers = [
        member_writer, address_writer, product_writer, sku_writer, spec_writer, opening_writer,
        order_writer, item_writer, payment_writer, after_sale_writer, after_sale_item_writer,
        refund_writer, stock_writer, flow_writer,
    ]
    for writer in writers:
        writer.close()
    print(f'数据生成完成：{product_count} 商品，{order_count} 订单，{after_sale_count} 售后，{completed_after_sales} 已完成退款')


def verify():
    checks = mysql("""
        SELECT 'products', COUNT(*) FROM smart_product_catalog.product_spu WHERE spu_no LIKE 'DEV-SPU-%'
        UNION ALL SELECT 'skus', COUNT(*) FROM smart_product_catalog.product_sku WHERE sku_no LIKE 'DEV-SKU-%'
        UNION ALL SELECT 'members', COUNT(*) FROM smart_product_system.member_user WHERE username LIKE 'dev_member_%'
        UNION ALL SELECT 'orders', COUNT(*) FROM smart_product_order.order_info WHERE request_no LIKE 'DEV-R-%'
        UNION ALL SELECT 'payments', COUNT(*) FROM smart_product_order.payment_record WHERE request_no LIKE 'DEV-P-%'
        UNION ALL SELECT 'after_sales', COUNT(*) FROM smart_product_order.after_sale WHERE request_no LIKE 'DEV-A-%'
        UNION ALL SELECT 'refunds', COUNT(*) FROM smart_product_order.refund_record WHERE refund_no LIKE 'DEVF-%'
        UNION ALL SELECT 'stocks', COUNT(*) FROM smart_product_inventory.inventory_stock WHERE sku_id IN (
            SELECT id FROM smart_product_catalog.product_sku WHERE sku_no LIKE 'DEV-SKU-%'
        )
        UNION ALL SELECT 'flows', COUNT(*) FROM smart_product_inventory.inventory_flow WHERE request_no LIKE 'DEV-%'
        UNION ALL SELECT 'orphan_order_items', COUNT(*) FROM smart_product_order.order_item i
            LEFT JOIN smart_product_order.order_info o ON o.id = i.order_id WHERE o.id IS NULL
        UNION ALL SELECT 'orphan_payments', COUNT(*) FROM smart_product_order.payment_record p
            LEFT JOIN smart_product_order.order_info o ON o.id = p.order_id WHERE o.id IS NULL
        UNION ALL SELECT 'negative_stocks', COUNT(*) FROM smart_product_inventory.inventory_stock
            WHERE sku_id IN (SELECT id FROM smart_product_catalog.product_sku WHERE sku_no LIKE 'DEV-SKU-%')
            AND (available_qty < 0 OR locked_qty < 0)
        UNION ALL SELECT 'stock_mismatches', COUNT(*) FROM smart_product_inventory.inventory_stock s
            JOIN smart_product_catalog.product_sku sku ON sku.id = s.sku_id AND sku.sku_no LIKE 'DEV-SKU-%'
            WHERE s.available_qty <> COALESCE((
                SELECT SUM(CASE WHEN f.operation_type IN ('INBOUND', 'RESERVE', 'RELEASE', 'RESTOCK') THEN f.change_qty ELSE 0 END)
                FROM smart_product_inventory.inventory_flow f
                WHERE f.warehouse_id = s.warehouse_id AND f.sku_id = s.sku_id
                AND (f.request_no LIKE 'DEV-%' OR f.request_no LIKE 'DEVO%' OR f.request_no LIKE 'DEVA%')
            ), 0);
    """, query=True)
    result = {row[0]: int(row[1]) for row in checks}
    for name, count in result.items():
        print(f'{name}: {count}')
    if any(result.get(name, 0) != 0 for name in ['orphan_order_items', 'orphan_payments', 'negative_stocks', 'stock_mismatches']):
        raise RuntimeError('开发数据完整性校验失败')
    if result.get('products', 0) == 0 or result.get('orders', 0) == 0:
        raise RuntimeError('开发数据尚未生成')
    return result


def main():
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    parser = argparse.ArgumentParser(description='管理 Smart Product 开发测试数据')
    parser.add_argument('action', choices=['backup', 'rebuild', 'seed', 'cleanup', 'verify'])
    parser.add_argument('--products', type=int, default=12_000)
    parser.add_argument('--orders', type=int, default=20_000)
    parser.add_argument('--members', type=int, default=100)
    args = parser.parse_args()
    if not 1000 <= args.products <= MAX_PRODUCTS:
        parser.error(f'商品数量需在 1000 到 {MAX_PRODUCTS} 之间')
    if not 1000 <= args.orders <= MAX_ORDERS:
        parser.error(f'订单数量需在 1000 到 {MAX_ORDERS} 之间')
    if not 10 <= args.members <= MAX_MEMBERS:
        parser.error(f'会员数量需在 10 到 {MAX_MEMBERS} 之间')
    subprocess.run(['docker', 'inspect', '-f', '{{.State.Running}}', MYSQL_CONTAINER], check=True, capture_output=True)
    if args.action == 'backup':
        backup()
    elif args.action == 'cleanup':
        cleanup()
    elif args.action == 'verify':
        verify()
    else:
        if args.action == 'rebuild':
            backup()
        cleanup()
        seed(args.products, args.orders, args.members)
        verify()


if __name__ == '__main__':
    main()
