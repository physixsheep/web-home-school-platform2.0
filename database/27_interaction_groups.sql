USE home_school_platform;

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS group_message (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    class_id BIGINT UNSIGNED NOT NULL COMMENT '群聊班级',
    sender_user_id BIGINT UNSIGNED NOT NULL COMMENT '发送用户',
    sender_role VARCHAR(20) NOT NULL COMMENT 'TEACHER/STUDENT/PARENT',
    content TEXT NOT NULL COMMENT '消息正文；纯附件时可空',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3),
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_group_message_class_time (class_id, created_at, id),
    KEY idx_group_message_sender (sender_user_id, created_at),
    CONSTRAINT fk_group_message_class FOREIGN KEY (class_id)
        REFERENCES school_class (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_group_message_sender FOREIGN KEY (sender_user_id)
        REFERENCES sys_user (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_group_message_role
        CHECK (sender_role IN ('TEACHER', 'STUDENT', 'PARENT'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='班级家校群聊消息';

-- 家长发送留言图片、文件及清理未提交临时附件所需权限。
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT role.id, permission.id
FROM sys_role role
JOIN sys_permission permission
  ON permission.permission_code IN ('file:upload', 'file:delete')
 AND permission.deleted = 0
 AND permission.status = 'ENABLED'
LEFT JOIN sys_role_permission existing
  ON existing.role_id = role.id
 AND existing.permission_id = permission.id
WHERE role.role_code = 'PARENT'
  AND role.deleted = 0
  AND existing.id IS NULL;
