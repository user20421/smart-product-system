import argparse
import hashlib
import io
import json
import os
import shutil
import sys
import tarfile
import uuid
from datetime import datetime
from pathlib import Path, PurePosixPath


ROOT = Path(__file__).resolve().parents[2]
SOURCE_DIR = Path(os.environ.get('STORAGE_LOCAL_DIR', ROOT.parent / 'smart-product-data' / 'storage'))
BACKUP_DIR = Path(os.environ.get('STORAGE_BACKUP_DIR', ROOT / 'deploy' / 'storage' / 'backups'))
WORK_DIR = ROOT / 'deploy' / 'storage' / 'work'


def digest(path):
    value = hashlib.sha256()
    with path.open('rb') as source:
        for chunk in iter(lambda: source.read(1024 * 1024), b''):
            value.update(chunk)
    return value.hexdigest()


def source_files():
    if not SOURCE_DIR.is_dir():
        raise FileNotFoundError(f'图片目录不存在: {SOURCE_DIR}')
    files = []
    for path in sorted(SOURCE_DIR.rglob('*')):
        if path.is_symlink():
            raise RuntimeError(f'图片目录不允许符号链接: {path}')
        if path.is_file():
            files.append((path, path.relative_to(SOURCE_DIR).as_posix()))
    return files


def create_backup(retention):
    if retention < 1:
        raise ValueError('retention must be at least 1')
    BACKUP_DIR.mkdir(parents=True, exist_ok=True)
    destination = BACKUP_DIR / f'smart-product-storage-{datetime.now().strftime("%Y%m%d-%H%M%S")}.tar.gz'
    partial = destination.with_suffix(destination.suffix + '.partial')
    files = source_files()
    manifest = []
    try:
        with tarfile.open(partial, 'w:gz') as archive:
            for path, relative in files:
                file_hash = digest(path)
                manifest.append({'path': relative, 'size': path.stat().st_size, 'sha256': file_hash})
                archive.add(path, arcname='storage/' + relative, recursive=False)
            content = json.dumps(manifest, ensure_ascii=False, indent=2).encode('utf-8')
            info = tarfile.TarInfo('manifest.json')
            info.size = len(content)
            archive.addfile(info, io.BytesIO(content))
        os.replace(partial, destination)
    finally:
        partial.unlink(missing_ok=True)
    backups = sorted(BACKUP_DIR.glob('smart-product-storage-*.tar.gz'), reverse=True)
    for old_backup in backups[retention:]:
        old_backup.unlink()
    print(f'图片备份完成: {destination}')
    print(f'文件数量: {len(files)}')
    print(f'压缩大小: {destination.stat().st_size} bytes')
    print(f'SHA256: {digest(destination)}')
    print(f'保留数量: {min(len(backups), retention)}')
    return destination


def latest_backup():
    backups = sorted(BACKUP_DIR.glob('smart-product-storage-*.tar.gz'), reverse=True)
    if not backups:
        raise FileNotFoundError(f'没有找到图片备份: {BACKUP_DIR}')
    return backups[0]


def safe_members(archive):
    for member in archive.getmembers():
        path = PurePosixPath(member.name)
        if path.is_absolute() or '..' in path.parts:
            raise RuntimeError(f'备份包含不安全路径: {member.name}')
        if member.issym() or member.islnk():
            raise RuntimeError(f'备份包含链接: {member.name}')
        if member.name != 'manifest.json' and not member.name.startswith('storage'):
            raise RuntimeError(f'备份包含未知文件: {member.name}')


def verify_backup(backup):
    if not backup.is_file():
        raise FileNotFoundError(backup)
    restore_dir = WORK_DIR / f'restore-{uuid.uuid4().hex}'
    try:
        with tarfile.open(backup, 'r:gz') as archive:
            safe_members(archive)
            manifest_file = archive.extractfile('manifest.json')
            if manifest_file is None:
                raise RuntimeError('备份缺少 manifest.json')
            manifest = json.load(manifest_file)
            restore_dir.mkdir(parents=True, exist_ok=True)
            archive.extractall(restore_dir, filter='data')
        total_size = 0
        for entry in manifest:
            relative = PurePosixPath(entry['path'])
            restored = restore_dir / 'storage' / Path(*relative.parts)
            if not restored.is_file():
                raise RuntimeError(f'恢复后缺少文件: {relative}')
            if restored.stat().st_size != entry['size'] or digest(restored) != entry['sha256']:
                raise RuntimeError(f'恢复文件校验失败: {relative}')
            total_size += entry['size']
        restored_files = [path for path in (restore_dir / 'storage').rglob('*') if path.is_file()]
        if len(restored_files) != len(manifest):
            raise RuntimeError(f'恢复文件数量不一致: {len(restored_files)} != {len(manifest)}')
        print(f'图片恢复验证通过: {backup}')
        print(f'{len(manifest)} 个文件、{total_size} 字节内容全部一致')
    finally:
        shutil.rmtree(restore_dir, ignore_errors=True)


def main():
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    parser = argparse.ArgumentParser(description='商品图片压缩备份、轮换和恢复校验')
    parser.add_argument('action', choices=['create', 'verify'], nargs='?', default='create')
    parser.add_argument('--file', type=Path, help='verify 使用的备份文件，默认使用最新备份')
    parser.add_argument('--retention', type=int, default=int(os.environ.get('STORAGE_BACKUP_RETENTION_COUNT', '7')))
    parser.add_argument('--verify', action='store_true', help='create 完成后立即执行恢复校验')
    args = parser.parse_args()
    if args.action == 'create':
        backup = create_backup(args.retention)
        if args.verify:
            verify_backup(backup)
    else:
        verify_backup(args.file or latest_backup())


if __name__ == '__main__':
    main()
