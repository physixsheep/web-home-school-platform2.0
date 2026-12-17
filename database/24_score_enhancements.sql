USE home_school_platform;

SET NAMES utf8mb4;

-- 学业成绩增强迁移：版本、发布状态、修改历史，可重复执行。

DROP PROCEDURE IF EXISTS ensure_score_column;

DELIMITER $$

CREATE PROCEDURE ensure_score_column(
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
        SET @score_ddl = CONCAT(
            'ALTER TABLE `', target_table, '` ADD COLUMN `',
            target_column, '` ', column_definition
        );
        PREPARE score_statement FROM @score_ddl;
        EXECUTE score_statement;
        DEALLOCATE PREPARE score_statement;
    END IF;
END$$

DELIMITER ;

CALL ensure_score_column(
    'score',
    'version',
    'INT UNSIGNED NOT NULL DEFAULT 1 COMMENT ''成绩版本号'' AFTER updated_by'
);

DROP PROCEDURE IF EXISTS ensure_score_column;

CREATE TABLE IF NOT EXISTS score_release (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    exam_id BIGINT UNSIGNED NOT NULL COMMENT '考试',
    class_id BIGINT UNSIGNED NOT NULL COMMENT '班级',
    subject_id BIGINT UNSIGNED NOT NULL COMMENT '学科',
    status VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED'
        COMMENT 'PUBLISHED/WITHDRAWN',
    published_by BIGINT UNSIGNED NOT NULL COMMENT '最近发布用户',
    published_at DATETIME(3) NOT NULL COMMENT '最近发布时间',
    withdrawn_by BIGINT UNSIGNED NULL COMMENT '最近撤回用户',
    withdrawn_at DATETIME(3) NULL COMMENT '最近撤回时间',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3),
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_score_release_scope (exam_id, class_id, subject_id),
    KEY idx_score_release_status (status, published_at),
    CONSTRAINT fk_score_release_exam FOREIGN KEY (exam_id)
        REFERENCES examination (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_score_release_class FOREIGN KEY (class_id)
        REFERENCES school_class (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_score_release_subject FOREIGN KEY (subject_id)
        REFERENCES subject (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_score_release_publisher FOREIGN KEY (published_by)
        REFERENCES sys_user (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_score_release_withdrawer FOREIGN KEY (withdrawn_by)
        REFERENCES sys_user (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_score_release_status
        CHECK (status IN ('PUBLISHED', 'WITHDRAWN'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='成绩发布状态';

CREATE TABLE IF NOT EXISTS score_change_history (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    score_id BIGINT UNSIGNED NOT NULL COMMENT '成绩记录',
    exam_id BIGINT UNSIGNED NOT NULL COMMENT '考试',
    class_id BIGINT UNSIGNED NOT NULL COMMENT '班级',
    subject_id BIGINT UNSIGNED NOT NULL COMMENT '学科',
    student_id BIGINT UNSIGNED NOT NULL COMMENT '学生',
    revision_no INT UNSIGNED NOT NULL COMMENT '成绩版本号',
    old_score DECIMAL(6,2) NULL COMMENT '修改前分数',
    new_score DECIMAL(6,2) NULL COMMENT '修改后分数',
    old_is_absent TINYINT NULL COMMENT '修改前是否缺考',
    new_is_absent TINYINT NOT NULL COMMENT '修改后是否缺考',
    old_remark VARCHAR(255) NULL COMMENT '修改前备注',
    new_remark VARCHAR(255) NULL COMMENT '修改后备注',
    changed_by BIGINT UNSIGNED NOT NULL COMMENT '修改用户',
    change_reason VARCHAR(255) NULL COMMENT '修改原因',
    changed_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_score_history_revision (score_id, revision_no),
    KEY idx_score_history_scope (exam_id, class_id, subject_id, changed_at),
    KEY idx_score_history_student (student_id, exam_id),
    CONSTRAINT fk_score_history_score FOREIGN KEY (score_id)
        REFERENCES score (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_score_history_student FOREIGN KEY (student_id)
        REFERENCES student (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_score_history_operator FOREIGN KEY (changed_by)
        REFERENCES sys_user (id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='成绩修改历史';

-- 旧版成绩没有独立发布状态，升级时将现有已发布考试的成绩标记为已发布。
INSERT INTO score_release
    (exam_id, class_id, subject_id, status, published_by, published_at)
SELECT s.exam_id,
       s.class_id,
       s.subject_id,
       'PUBLISHED',
       e.created_by,
       COALESCE(e.updated_at, e.created_at, CURRENT_TIMESTAMP(3))
FROM score s
JOIN examination e ON e.id = s.exam_id AND e.deleted = 0
WHERE s.deleted = 0
  AND e.status = 'PUBLISHED'
GROUP BY s.exam_id, s.class_id, s.subject_id, e.created_by, e.updated_at, e.created_at
ON DUPLICATE KEY UPDATE id = id;
