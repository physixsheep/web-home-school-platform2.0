USE home_school_platform;

SET NAMES utf8mb4;

-- 用户、注册、首次改密与自定义角色迁移，可重复执行。

DROP PROCEDURE IF EXISTS ensure_user_role_column;

DELIMITER $$

CREATE PROCEDURE ensure_user_role_column(
    IN target_table VARCHAR(64),
    IN target_column VARCHAR(64),
    IN column_definition VARCHAR(500)
)
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = target_table
          AND COLUMN_NAME = target_column
    ) THEN
        SET @user_role_ddl = CONCAT(
            'ALTER TABLE `', target_table, '` ADD COLUMN `',
            target_column, '` ', column_definition
        );
        PREPARE user_role_statement FROM @user_role_ddl;
        EXECUTE user_role_statement;
        DEALLOCATE PREPARE user_role_statement;
    END IF;
END$$

DELIMITER ;

CALL ensure_user_role_column(
    'sys_user',
    'must_change_pwd',
    'TINYINT NOT NULL DEFAULT 0 COMMENT ''首次登录是否必须改密'' AFTER token_version'
);

CALL ensure_user_role_column(
    'sys_role',
    'base_role_code',
    'VARCHAR(20) NULL COMMENT ''基础业务角色'' AFTER role_code'
);

DROP PROCEDURE IF EXISTS ensure_user_role_column;

UPDATE sys_role
SET base_role_code = role_code
WHERE role_code IN ('ADMIN', 'TEACHER', 'STUDENT', 'PARENT')
  AND (base_role_code IS NULL OR base_role_code = '');

INSERT INTO sys_permission
    (permission_code, permission_name, permission_type, route_path, sort_order, status)
VALUES
    ('role:manage', '角色管理', 'ACTION', NULL, 35, 'ENABLED'),
    ('menu:admin:roles', '角色权限', 'MENU', '/admin/roles', 35, 'ENABLED')
ON DUPLICATE KEY UPDATE
    permission_name = VALUES(permission_name),
    permission_type = VALUES(permission_type),
    route_path = VALUES(route_path),
    sort_order = VALUES(sort_order),
    status = 'ENABLED',
    deleted = 0;

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role r
JOIN sys_permission p
  ON p.permission_code IN ('role:manage', 'menu:admin:roles')
 AND p.deleted = 0
 AND p.status = 'ENABLED'
LEFT JOIN sys_role_permission existing
  ON existing.role_id = r.id
 AND existing.permission_id = p.id
WHERE r.role_code = 'ADMIN'
  AND r.deleted = 0
  AND existing.id IS NULL;
