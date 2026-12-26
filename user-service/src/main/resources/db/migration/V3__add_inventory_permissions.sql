INSERT INTO sys_permission (
    id, parent_id, code, name, type, path, sort, status,
    created_at, created_by, updated_at, updated_by, version, deleted
) VALUES
    (130, 0, 'inventory:view', '查看库存', 'API', '/api/admin/inventory/**', 40, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (131, 0, 'inventory:manage', '管理库存', 'API', '/api/admin/inventory/**', 41, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0);

INSERT INTO sys_role_permission (id, role_id, permission_id) VALUES
    (130, 2, 130);
