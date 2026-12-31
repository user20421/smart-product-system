import argparse
import gzip
import hashlib
import os
import secrets
import shlex
import subprocess
import sys
import tempfile
import time
import uuid
from datetime import datetime
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
BACKUP_DIR = Path(os.environ.get('MYSQL_BACKUP_DIR', ROOT / 'deploy' / 'mysql' / 'backups'))
SOURCE_CONTAINER = os.environ.get('MYSQL_CONTAINER', 'smart-product-mysql')
DATABASES = (
    'smart_product_catalog',
    'smart_product_system',
    'smart_product_inventory',
    'smart_product_order',
)


def run(args, timeout=60):
    return subprocess.run(args, check=True, capture_output=True, timeout=timeout)


def mysql(container, sql, password=None):
    if password is None:
        script = 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -N -B -e ' + shlex.quote(sql)
        args = ['docker', 'exec', container, 'sh', '-c', script]
    else:
        args = ['docker', 'exec', container, 'mysql', '-uroot', f'-p{password}', '-N', '-B', '-e', sql]
    return run(args).stdout.decode().strip()


def dump(path):
    quoted_databases = ' '.join(DATABASES)
    script = (
        'mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --quick '
        '--hex-blob --routines --events --triggers --set-gtid-purged=OFF '
        '--source-data=2 --databases ' + quoted_databases
    )
    with tempfile.TemporaryFile() as errors, gzip.open(path, 'wb') as output:
        process = subprocess.Popen(
            ['docker', 'exec', SOURCE_CONTAINER, 'sh', '-c', script],
            stdout=subprocess.PIPE,
            stderr=errors,
        )
        try:
            for chunk in iter(lambda: process.stdout.read(1024 * 1024), b''):
                output.write(chunk)
            process.stdout.close()
            return_code = process.wait(timeout=180)
        finally:
            if process.poll() is None:
                process.kill()
                process.wait()
        errors.seek(0)
        error_text = errors.read().decode(errors='replace').strip()
        if return_code != 0:
            raise RuntimeError(f'mysqldump failed: {error_text}')
    if path.stat().st_size == 0:
        raise RuntimeError('mysqldump produced an empty backup')


def digest(path):
    value = hashlib.sha256()
    with path.open('rb') as source:
        for chunk in iter(lambda: source.read(1024 * 1024), b''):
            value.update(chunk)
    return value.hexdigest()


def create_backup(retention):
    if retention < 1:
        raise ValueError('retention must be at least 1')
    BACKUP_DIR.mkdir(parents=True, exist_ok=True)
    timestamp = datetime.now().strftime('%Y%m%d-%H%M%S')
    destination = BACKUP_DIR / f'smart-product-{timestamp}.sql.gz'
    partial = destination.with_suffix(destination.suffix + '.partial')
    try:
        dump(partial)
        os.replace(partial, destination)
    finally:
        partial.unlink(missing_ok=True)
    backups = sorted(BACKUP_DIR.glob('smart-product-*.sql.gz'), reverse=True)
    for old_backup in backups[retention:]:
        old_backup.unlink()
    print(f'备份完成: {destination}')
    print(f'大小: {destination.stat().st_size} bytes')
    print(f'SHA256: {digest(destination)}')
    print(f'保留数量: {min(len(backups), retention)}')
    return destination


def latest_backup():
    backups = sorted(BACKUP_DIR.glob('smart-product-*.sql.gz'), reverse=True)
    if not backups:
        raise FileNotFoundError(f'没有找到备份: {BACKUP_DIR}')
    return backups[0]


def wait_mysql(container, password):
    deadline = time.monotonic() + 120
    while time.monotonic() < deadline:
        result = subprocess.run(
            ['docker', 'exec', container, 'mysql', '-uroot', f'-p{password}', '-e', 'SELECT 1'],
            capture_output=True,
            timeout=10,
        )
        if result.returncode == 0:
            return
        time.sleep(2)
    raise TimeoutError('恢复用空 MySQL 实例启动超时')


def restore(container, password, backup):
    with gzip.open(backup, 'rb') as source, tempfile.TemporaryFile() as errors:
        process = subprocess.Popen(
            ['docker', 'exec', '-i', container, 'mysql', '-uroot', f'-p{password}'],
            stdin=subprocess.PIPE,
            stdout=subprocess.DEVNULL,
            stderr=errors,
        )
        try:
            for chunk in iter(lambda: source.read(1024 * 1024), b''):
                process.stdin.write(chunk)
            process.stdin.close()
            return_code = process.wait(timeout=300)
        finally:
            if process.poll() is None:
                process.kill()
                process.wait()
        errors.seek(0)
        error_text = errors.read().decode(errors='replace').strip()
        if return_code != 0:
            raise RuntimeError('备份导入失败: ' + error_text)


def table_names(container, password=None):
    schemas = ','.join(f"'{database}'" for database in DATABASES)
    output = mysql(
        container,
        'SELECT table_schema, table_name FROM information_schema.tables '
        f"WHERE table_schema IN ({schemas}) AND table_type='BASE TABLE' "
        'ORDER BY table_schema, table_name',
        password,
    )
    return [tuple(line.split('\t')) for line in output.splitlines() if line]


def table_counts(container, password=None):
    tables = table_names(container, password)
    if not tables:
        raise RuntimeError('业务库中没有表')
    queries = []
    for schema, table in tables:
        safe_schema = schema.replace('`', '``')
        safe_table = table.replace('`', '``')
        queries.append(f"SELECT '{schema}.{table}', COUNT(*) FROM `{safe_schema}`.`{safe_table}`")
    output = mysql(container, ' UNION ALL '.join(queries), password)
    return {line.split('\t')[0]: int(line.split('\t')[1]) for line in output.splitlines()}


def verify_backup(backup):
    if not backup.is_file():
        raise FileNotFoundError(backup)
    container = 'smart-product-restore-check-' + uuid.uuid4().hex[:12]
    password = secrets.token_hex(16)
    created = False
    try:
        run([
            'docker', 'run', '--detach', '--rm', '--name', container,
            '--env', f'MYSQL_ROOT_PASSWORD={password}',
            '--env', 'MYSQL_ROOT_HOST=%',
            'mysql:8.4.13',
        ])
        created = True
        wait_mysql(container, password)
        restore(container, password, backup)
        expected = table_counts(SOURCE_CONTAINER)
        actual = table_counts(container, password)
        if actual != expected:
            differences = {
                table: (expected.get(table), actual.get(table))
                for table in set(expected) | set(actual)
                if expected.get(table) != actual.get(table)
            }
            raise RuntimeError(f'恢复对账失败: {differences}')
        print(f'空实例恢复验证通过: {backup}')
        print(f'四个业务库、{len(actual)} 张表的记录数全部一致')
    finally:
        if created:
            subprocess.run(['docker', 'rm', '-f', container], capture_output=True, timeout=30)


def main():
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    parser = argparse.ArgumentParser(description='MySQL 压缩备份、轮换和空实例恢复验证')
    parser.add_argument('action', choices=['create', 'verify'], nargs='?', default='create')
    parser.add_argument('--file', type=Path, help='verify 使用的备份文件，默认使用最新备份')
    parser.add_argument(
        '--retention', type=int,
        default=int(os.environ.get('BACKUP_RETENTION_COUNT', '7')),
        help='保留的最近备份数量，默认 7',
    )
    parser.add_argument('--verify', action='store_true', help='create 完成后立即执行空实例恢复验证')
    args = parser.parse_args()
    if args.action == 'create':
        backup = create_backup(args.retention)
        if args.verify:
            verify_backup(backup)
    else:
        verify_backup(args.file or latest_backup())


if __name__ == '__main__':
    main()
