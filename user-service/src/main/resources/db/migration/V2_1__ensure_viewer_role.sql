INSERT INTO sys_role (
    id, code, name, description, status,
    created_at, created_by, updated_at, updated_by, version, deleted
)
SELECT 2, 'ROLE_VIEWER', '商品查看员', '仅允许查看商品相关数据', 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0
WHERE NOT EXISTS (
    SELECT 1 FROM sys_role WHERE code = 'ROLE_VIEWER'
);
