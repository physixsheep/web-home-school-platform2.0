USE home_school_platform;

SET NAMES utf8mb4;

-- 作业增强迁移：作业类型、迟交宽限、迟交状态与自动提醒记录，可重复执行。

DROP PROCEDURE IF EXISTS ensure_assignment_column;

DELIMITER $$

CREATE PROCEDURE ensure_assignment_column(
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
        SET @assignment_ddl = CONCAT(
            'ALTER TABLE `', target_table, '` ADD COLUMN `',
            target_column, '` ', column_definition
        );
        PREPARE assignment_statement FROM @assignment_ddl;
        EXECUTE assignment_statement;
        DEALLOCATE PREPARE assignment_statement;
    END IF;
END$$

CREATE PROCEDURE replace_assignment_check(
    IN target_table VARCHAR(64),
    IN check_name VARCHAR(64),
    IN check_expression VARCHAR(1000)
)
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.TABLE_CONSTRAINTS
        WHERE CONSTRAINT_SCHEMA = DATABASE()
          AND TABLE_NAME = target_table
          AND CONSTRAINT_NAME = check_name
          AND CONSTRAINT_TYPE = 'CHECK'
    ) THEN
        SET @drop_check_sql = CONCAT(
            'ALTER TABLE `', target_table, '` DROP CHECK `', check_name, '`'
        );
        PREPARE drop_check_statement FROM @drop_check_sql;
        EXECUTE drop_check_statement;
        DEALLOCATE PREPARE drop_check_statement;
    END IF;
    SET @add_check_sql = CONCAT(
        'ALTER TABLE `', target_table, '` ADD CONSTRAINT `', check_name,
        '` CHECK (', check_expression, ')'
    );
    PREPARE add_check_statement FROM @add_check_sql;
    EXECUTE add_check_statement;
    DEALLOCATE PREPARE add_check_statement;
END$$

DELIMITER ;

CALL ensure_assignment_column(
    'assignment',
    'assignment_type',
    'VARCHAR(20) NOT NULL DEFAULT ''WRITTEN'' COMMENT ''WRITTEN/ORAL/PRACTICAL'' AFTER content'
);

CALL ensure_assignment_column(
    'assignment',
    'late_submit_hours',
    'INT UNSIGNED NOT NULL DEFAULT 12 COMMENT ''截止后允许迟交小时数'' AFTER deadline'
);

CALL replace_assignment_check(
    'assignment',
    'chk_assignment_type',
    'assignment_type IN (''WRITTEN'', ''ORAL'', ''PRACTICAL'')'
);

CALL replace_assignment_check(
    'assignment',
    'chk_assignment_late_hours',
    'late_submit_hours <= 168'
);

CALL replace_assignment_check(
    'assignment_submission',
    'chk_submission_status',
    'status IN (''SUBMITTED'', ''LATE'', ''GRADED'', ''RETURNED'')'
);

DROP PROCEDURE IF EXISTS ensure_assignment_column;
DROP PROCEDURE IF EXISTS replace_assignment_check;

UPDATE assignment
SET assignment_type = 'WRITTEN'
WHERE assignment_type IS NULL OR assignment_type = '';

CREATE TABLE IF NOT EXISTS assignment_reminder_log (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    assignment_id BIGINT UNSIGNED NOT NULL COMMENT '作业',
    reminder_type VARCHAR(30) NOT NULL COMMENT 'BEFORE_24H/BEFORE_2H',
    sent_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '发送时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_assignment_reminder_type (assignment_id, reminder_type),
    CONSTRAINT fk_assignment_reminder_assignment FOREIGN KEY (assignment_id)
        REFERENCES assignment (id) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='作业自动提醒记录';
