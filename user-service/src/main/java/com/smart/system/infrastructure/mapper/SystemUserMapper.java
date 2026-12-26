package com.smart.system.infrastructure.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smart.system.infrastructure.po.SystemUserEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface SystemUserMapper extends BaseMapper<SystemUserEntity> {

    @Select("""
            SELECT r.code
            FROM sys_role r
            JOIN sys_user_role ur ON ur.role_id = r.id
            WHERE ur.user_id = #{userId}
              AND r.status = 'ENABLED'
              AND r.deleted = 0
            ORDER BY r.code
            """)
    List<String> selectRoleCodes(@Param("userId") Long userId);

    @Select("""
            SELECT DISTINCT p.code
            FROM sys_permission p
            JOIN sys_role_permission rp ON rp.permission_id = p.id
            JOIN sys_role r ON r.id = rp.role_id
            JOIN sys_user_role ur ON ur.role_id = r.id
            WHERE ur.user_id = #{userId}
              AND p.status = 'ENABLED'
              AND p.deleted = 0
              AND r.status = 'ENABLED'
              AND r.deleted = 0
            ORDER BY p.code
            """)
    List<String> selectPermissionCodes(@Param("userId") Long userId);
}
