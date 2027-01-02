package com.smart.system.infrastructure.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AdminBootstrapMapper {

    @Insert("""
            INSERT INTO sys_role (id, code, name, description, status, created_at, created_by, updated_at, updated_by, version, deleted)
            VALUES (1, 'ROLE_ADMIN', '系统管理员', '拥有全部后台权限', 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0)
            ON DUPLICATE KEY UPDATE code = VALUES(code)
            """)
    int insertRole();

    @Insert("""
            INSERT INTO sys_permission (id, parent_id, code, name, type, path, sort, status, created_at, created_by, updated_at, updated_by, version, deleted)
            VALUES (1, 0, '*', '全部权限', 'API', '/**', 0, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0)
            ON DUPLICATE KEY UPDATE code = VALUES(code)
            """)
    int insertPermission();

    @Insert("""
            INSERT INTO sys_user_role (id, user_id, role_id) VALUES (1, 1, 1)
            ON DUPLICATE KEY UPDATE user_id = VALUES(user_id)
            """)
    int linkRole();

    @Insert("""
            INSERT INTO sys_role_permission (id, role_id, permission_id) VALUES (1, 1, 1)
            ON DUPLICATE KEY UPDATE role_id = VALUES(role_id)
            """)
    int linkPermission();
}
