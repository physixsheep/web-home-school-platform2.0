USE home_school_platform;

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS backup_record (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    backup_name VARCHAR(180) NOT NULL COMMENT '备份名称',
    file_name VARCHAR(255) NOT NULL COMMENT '备份文件名',
    backup_type VARCHAR(20) NOT NULL COMMENT 'FULL/INCREMENTAL',
    trigger_type VARCHAR(30) NOT NULL COMMENT 'MANUAL/AUTO/PRE_RESTORE',
    status VARCHAR(20) NOT NULL DEFAULT 'RUNNING'
        COMMENT 'RUNNING/SUCCESS/FAILED',
    base_backup_id BIGINT UNSIGNED NULL COMMENT '增量备份基于的上一次备份',
    table_count INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '数据库业务表总数',
    included_table_count INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '本次文件包含表数',
    total_rows BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '本次文件包含行数',
    file_size BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '文件字节数',
    checksum_sha256 CHAR(64) NULL COMMENT '文件 SHA-256',
    note VARCHAR(500) NULL COMMENT '备份说明',
    error_message VARCHAR(1000) NULL COMMENT '失败原因',
    created_by BIGINT UNSIGNED NULL COMMENT '创建用户；自动任务为空',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    completed_at DATETIME(3) NULL COMMENT '完成时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_backup_file_name (file_name),
    KEY idx_backup_created (created_at),
    KEY idx_backup_type_status (backup_type, status, created_at),
    CONSTRAINT fk_backup_base FOREIGN KEY (base_backup_id)
        REFERENCES backup_record (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_backup_creator FOREIGN KEY (created_by)
        REFERENCES sys_user (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_backup_type CHECK (backup_type IN ('FULL', 'INCREMENTAL')),
    CONSTRAINT chk_backup_trigger
        CHECK (trigger_type IN ('MANUAL', 'AUTO', 'PRE_RESTORE')),
    CONSTRAINT chk_backup_status
        CHECK (status IN ('RUNNING', 'SUCCESS', 'FAILED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='数据备份记录';

CREATE TABLE IF NOT EXISTS backup_table_manifest (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    backup_id BIGINT UNSIGNED NOT NULL COMMENT '备份记录',
    table_name VARCHAR(128) NOT NULL COMMENT '表名',
    row_count BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '表行数',
    content_hash CHAR(64) NOT NULL COMMENT '表内容哈希',
    included TINYINT NOT NULL DEFAULT 0 COMMENT '是否写入本次备份文件',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_backup_manifest_table (backup_id, table_name),
    KEY idx_backup_manifest_hash (table_name, content_hash),
    CONSTRAINT fk_manifest_backup FOREIGN KEY (backup_id)
        REFERENCES backup_record (id) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='备份包含的业务表清单';

INSERT INTO sys_permission
    (permission_code, permission_name, permission_type, route_path, sort_order, status)
VALUES
    ('backup:manage', '数据备份与恢复', 'ACTION', NULL, 65, 'ENABLED'),
    ('menu:admin:backups', '数据备份', 'MENU', '/admin/backups', 65, 'ENABLED')
ON DUPLICATE KEY UPDATE
    permission_name = VALUES(permission_name),
    permission_type = VALUES(permission_type),
    route_path = VALUES(route_path),
    sort_order = VALUES(sort_order),
    status = 'ENABLED',
    deleted = 0;

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT role.id, permission.id
FROM sys_role role
JOIN sys_permission permission
  ON permission.permission_code IN ('backup:manage', 'menu:admin:backups')
 AND permission.deleted = 0
 AND permission.status = 'ENABLED'
LEFT JOIN sys_role_permission existing
  ON existing.role_id = role.id
 AND existing.permission_id = permission.id
WHERE role.role_code = 'ADMIN'
  AND role.deleted = 0
  AND existing.id IS NULL;
