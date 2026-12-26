INSERT IGNORE INTO sys_role_permission (id, role_id, permission_id)
SELECT 130, 2, 130
FROM sys_role
WHERE id = 2
  AND code = 'ROLE_VIEWER'
  AND deleted = 0;
