USE home_school_platform;

SET NAMES utf8mb4;

-- 通知公告增强迁移：类型、置顶、有效期、提醒时间与站内消息中心，可重复执行。

DROP PROCEDURE IF EXISTS ensure_notice_column;

DELIMITER $$

CREATE PROCEDURE ensure_notice_column(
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
        SET @notice_ddl = CONCAT(
            'ALTER TABLE `', target_table, '` ADD COLUMN `',
            target_column, '` ', column_definition
        );
        PREPARE notice_statement FROM @notice_ddl;
        EXECUTE notice_statement;
        DEALLOCATE PREPARE notice_statement;
    END IF;
END$$

DELIMITER ;

CALL ensure_notice_column(
    'notice',
    'notice_type',
    'VARCHAR(30) NOT NULL DEFAULT ''GENERAL'' COMMENT ''通知类型'' AFTER content'
);

CALL ensure_notice_column(
    'notice',
    'is_top',
    'TINYINT NOT NULL DEFAULT 0 COMMENT ''是否置顶'' AFTER notice_type'
);

CALL ensure_notice_column(
    'notice',
    'expires_at',
    'DATETIME(3) NULL COMMENT ''过期时间'' AFTER is_top'
);

CALL ensure_notice_column(
    'notice',
    'reminded_at',
    'DATETIME(3) NULL COMMENT ''最近一次未读提醒时间'' AFTER expires_at'
);

DROP PROCEDURE IF EXISTS ensure_notice_column;

UPDATE notice
SET notice_type = 'GENERAL'
WHERE notice_type IS NULL OR notice_type = '';

UPDATE notice
SET is_top = COALESCE(is_top, 0);

CREATE TABLE IF NOT EXISTS user_notification (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id BIGINT UNSIGNED NOT NULL COMMENT '接收用户',
    notice_id BIGINT UNSIGNED NULL COMMENT '关联通知',
    notification_type VARCHAR(30) NOT NULL COMMENT '通知消息类型',
    title VARCHAR(200) NOT NULL COMMENT '标题',
    content VARCHAR(500) NOT NULL COMMENT '内容摘要',
    is_read TINYINT NOT NULL DEFAULT 0 COMMENT '是否已读',
    read_at DATETIME(3) NULL COMMENT '阅读时间',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_user_notification_user_state (user_id, is_read, created_at),
    KEY idx_user_notification_notice (notice_id),
    CONSTRAINT fk_user_notification_user FOREIGN KEY (user_id)
        REFERENCES sys_user (id) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT fk_user_notification_notice FOREIGN KEY (notice_id)
        REFERENCES notice (id) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='站内消息通知';
