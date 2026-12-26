INSERT INTO sys_user (
    id, username, password_hash, nickname, status,
    created_at, created_by, updated_at, updated_by, version, deleted
) VALUES
    (1, 'admin', '$2a$10$EMRpbsMCrk71H4FaAebUBeMK3JcpiqbuyS0dyjQhvw5RK0lAtzNg2', '系统管理员', 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (2, 'viewer', '$2a$10$w7P9JIMhGrBeq4xCZWjp2OgBO/aS.fwCgOH6NHPmFSQ37nSCrp0.K', '商品查看员', 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0);

INSERT INTO sys_role (
    id, code, name, description, status,
    created_at, created_by, updated_at, updated_by, version, deleted
) VALUES
    (1, 'ROLE_ADMIN', '系统管理员', '拥有全部后台权限', 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (2, 'ROLE_VIEWER', '商品查看员', '仅允许查看商品相关数据', 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0);

INSERT INTO sys_permission (
    id, parent_id, code, name, type, path, sort, status,
    created_at, created_by, updated_at, updated_by, version, deleted
) VALUES
    (1, 0, '*', '全部权限', 'API', '/**', 0, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (100, 0, 'product:view', '查看商品', 'API', '/api/admin/products/**', 10, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (101, 0, 'product:manage', '管理商品', 'API', '/api/admin/products/**', 11, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (110, 0, 'category:view', '查看分类', 'API', '/api/admin/categories/**', 20, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (111, 0, 'category:manage', '管理分类', 'API', '/api/admin/categories/**', 21, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (120, 0, 'brand:view', '查看品牌', 'API', '/api/admin/brands/**', 30, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (121, 0, 'brand:manage', '管理品牌', 'API', '/api/admin/brands/**', 31, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (200, 0, 'system:user', '用户管理', 'API', '/api/admin/users/**', 40, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0);

INSERT INTO sys_user_role (id, user_id, role_id) VALUES
    (1, 1, 1),
    (2, 2, 2);

INSERT INTO sys_role_permission (id, role_id, permission_id) VALUES
    (1, 1, 1),
    (100, 2, 100),
    (110, 2, 110),
    (120, 2, 120);
