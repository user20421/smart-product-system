import os
import shlex
import subprocess
import sys
import time


PRIMARY = os.environ.get('MYSQL_CONTAINER', 'smart-product-mysql')
REPLICA = os.environ.get('MYSQL_REPLICA_CONTAINER', 'smart-product-mysql-replica')
REPL_PASSWORD = os.environ.get('REPL_PASSWORD', 'Repl@123456')


def mysql(container, sql, include_headers=False):
    flags = '' if include_headers else '-N -B'
    script = f'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" {flags} -e ' + shlex.quote(sql)
    return subprocess.run(
        ['docker', 'exec', container, 'sh', '-c', script],
        check=True, capture_output=True, text=True, timeout=30,
    ).stdout.strip()


def replica_status():
    status = {}
    for line in mysql(REPLICA, 'SHOW REPLICA STATUS\\G', include_headers=True).splitlines():
        if ':' in line:
            key, value = line.strip().split(':', 1)
            status[key] = value.strip()
    return status


def wait_until_ready():
    deadline = time.monotonic() + 90
    while time.monotonic() < deadline:
        status = replica_status()
        if status.get('Replica_IO_Running') == 'Yes' and status.get('Replica_SQL_Running') == 'Yes':
            if status.get('Last_IO_Error') or status.get('Last_SQL_Error'):
                raise RuntimeError(f"复制错误: {status.get('Last_IO_Error')} {status.get('Last_SQL_Error')}")
            print(f"复制正常: IO=Yes, SQL=Yes, delay={status.get('Seconds_Behind_Source')}s")
            return
        time.sleep(2)
    raise TimeoutError('复制启动超时')


def main():
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    status = replica_status()
    if not status.get('Source_Host'):
        binary_log = mysql(PRIMARY, 'SHOW BINARY LOG STATUS').split('\t')
        if len(binary_log) < 2:
            raise RuntimeError('无法读取主库 binlog 位点')
        source_file, source_position = binary_log[0], binary_log[1]
        escaped_password = REPL_PASSWORD.replace("'", "''")
        mysql(REPLICA,
              "CHANGE REPLICATION SOURCE TO "
              "SOURCE_HOST='mysql', SOURCE_PORT=3306, SOURCE_USER='repl', "
              f"SOURCE_PASSWORD='{escaped_password}', SOURCE_LOG_FILE='{source_file}', "
              f"SOURCE_LOG_POS={source_position}, GET_SOURCE_PUBLIC_KEY=1")
        print(f'已配置复制起点: {source_file}:{source_position}')
    mysql(REPLICA, 'START REPLICA')
    mysql(REPLICA, 'SET GLOBAL read_only=ON')
    mysql(REPLICA, 'SET GLOBAL super_read_only=ON')
    wait_until_ready()


if __name__ == '__main__':
    main()
