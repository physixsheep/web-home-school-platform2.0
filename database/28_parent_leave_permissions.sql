USE home_school_platform;

SET NAMES utf8mb4;

-- 允许已绑定孩子的家长为孩子提交请假并撤销待审批申请。
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT role.id, permission.id
FROM sys_role role
JOIN sys_permission permission
  ON permission.permission_code IN ('leave:submit', 'leave:cancel')
 AND permission.deleted = 0
 AND permission.status = 'ENABLED'
LEFT JOIN sys_role_permission existing
  ON existing.role_id = role.id
 AND existing.permission_id = permission.id
WHERE role.role_code = 'PARENT'
  AND role.deleted = 0
  AND existing.id IS NULL;
