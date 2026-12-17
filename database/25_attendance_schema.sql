USE home_school_platform;

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS attendance (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    student_id BIGINT UNSIGNED NOT NULL COMMENT '学生',
    class_id BIGINT UNSIGNED NOT NULL COMMENT '登记时班级快照',
    attendance_date DATE NOT NULL COMMENT '考勤日期',
    status VARCHAR(20) NOT NULL COMMENT 'NORMAL/LATE/EARLY_LEAVE/ABSENT/LEAVE',
    remark VARCHAR(255) NULL COMMENT '备注',
    recorded_by BIGINT UNSIGNED NOT NULL COMMENT '登记用户',
    leave_request_id BIGINT UNSIGNED NULL COMMENT '关联请假申请',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3),
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_attendance_student_date (student_id, attendance_date),
    KEY idx_attendance_class_date (class_id, attendance_date, status),
    KEY idx_attendance_date_status (attendance_date, status),
    CONSTRAINT fk_attendance_student FOREIGN KEY (student_id)
        REFERENCES student (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_attendance_class FOREIGN KEY (class_id)
        REFERENCES school_class (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_attendance_recorder FOREIGN KEY (recorded_by)
        REFERENCES sys_user (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_attendance_leave FOREIGN KEY (leave_request_id)
        REFERENCES leave_request (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_attendance_status
        CHECK (status IN ('NORMAL', 'LATE', 'EARLY_LEAVE', 'ABSENT', 'LEAVE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='学生每日考勤';

CREATE TABLE IF NOT EXISTS attendance_alert_log (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    student_id BIGINT UNSIGNED NOT NULL COMMENT '学生',
    attendance_month CHAR(7) NOT NULL COMMENT '月份 YYYY-MM',
    alert_type VARCHAR(30) NOT NULL COMMENT 'LATE/EARLY_LEAVE/ABSENT',
    threshold_value INT UNSIGNED NOT NULL COMMENT '触发阈值',
    actual_count INT UNSIGNED NOT NULL COMMENT '触发时次数',
    notified_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_attendance_alert_month (student_id, attendance_month, alert_type),
    KEY idx_attendance_alert_student (student_id, attendance_month),
    CONSTRAINT fk_attendance_alert_student FOREIGN KEY (student_id)
        REFERENCES student (id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='考勤异常提醒记录';

INSERT INTO sys_permission
    (permission_code, permission_name, permission_type, route_path, sort_order, status)
VALUES
    ('attendance:manage', '考勤登记与统计', 'ACTION', NULL, 175, 'ENABLED'),
    ('attendance:read', '个人考勤查看', 'ACTION', NULL, 176, 'ENABLED'),
    ('menu:admin:attendance', '考勤统计', 'MENU', '/admin/attendance', 125, 'ENABLED'),
    ('menu:teacher:attendance', '考勤管理', 'MENU', '/teacher/attendance', 35, 'ENABLED'),
    ('menu:student:attendance', '我的考勤', 'MENU', '/student/attendance', 35, 'ENABLED'),
    ('menu:parent:attendance', '孩子考勤', 'MENU', '/parent/attendance', 35, 'ENABLED')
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
  ON p.permission_code IN ('attendance:manage', 'attendance:read', 'menu:admin:attendance')
 AND p.deleted = 0 AND p.status = 'ENABLED'
LEFT JOIN sys_role_permission existing
  ON existing.role_id = r.id AND existing.permission_id = p.id
WHERE r.role_code = 'ADMIN'
  AND r.deleted = 0
  AND existing.id IS NULL;

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role r
JOIN sys_permission p
  ON p.permission_code IN ('attendance:manage', 'attendance:read', 'menu:teacher:attendance')
 AND p.deleted = 0 AND p.status = 'ENABLED'
LEFT JOIN sys_role_permission existing
  ON existing.role_id = r.id AND existing.permission_id = p.id
WHERE r.role_code = 'TEACHER'
  AND r.deleted = 0
  AND existing.id IS NULL;

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role r
JOIN sys_permission p
  ON p.permission_code IN ('attendance:read', 'menu:student:attendance')
 AND p.deleted = 0 AND p.status = 'ENABLED'
LEFT JOIN sys_role_permission existing
  ON existing.role_id = r.id AND existing.permission_id = p.id
WHERE r.role_code = 'STUDENT'
  AND r.deleted = 0
  AND existing.id IS NULL;

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role r
JOIN sys_permission p
  ON p.permission_code IN ('attendance:read', 'menu:parent:attendance')
 AND p.deleted = 0 AND p.status = 'ENABLED'
LEFT JOIN sys_role_permission existing
  ON existing.role_id = r.id AND existing.permission_id = p.id
WHERE r.role_code = 'PARENT'
  AND r.deleted = 0
  AND existing.id IS NULL;
