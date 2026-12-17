USE home_school_platform;

SET NAMES utf8mb4;

-- 基础权限体系迁移：兼容既有数据库，可重复执行。

DROP PROCEDURE IF EXISTS ensure_security_column;

DELIMITER $$

CREATE PROCEDURE ensure_security_column(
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
        SET @security_ddl = CONCAT(
            'ALTER TABLE `', target_table, '` ADD COLUMN `',
            target_column, '` ', column_definition
        );
        PREPARE security_statement FROM @security_ddl;
        EXECUTE security_statement;
        DEALLOCATE PREPARE security_statement;
    END IF;
END$$

DELIMITER ;

CALL ensure_security_column(
    'sys_user',
    'failed_login_count',
    'INT UNSIGNED NOT NULL DEFAULT 0 COMMENT ''连续登录失败次数'' AFTER token_version'
);

CALL ensure_security_column(
    'sys_user',
    'locked_until',
    'DATETIME(3) NULL COMMENT ''账号锁定截止时间'' AFTER failed_login_count'
);

DROP PROCEDURE IF EXISTS ensure_security_column;

CREATE TABLE IF NOT EXISTS sys_permission (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    parent_id BIGINT UNSIGNED NULL COMMENT '父级权限',
    permission_code VARCHAR(100) NOT NULL COMMENT '权限编码',
    permission_name VARCHAR(100) NOT NULL COMMENT '权限名称',
    permission_type VARCHAR(20) NOT NULL COMMENT 'MENU/ACTION',
    route_path VARCHAR(200) NULL COMMENT '菜单路由',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '展示顺序',
    status VARCHAR(20) NOT NULL DEFAULT 'ENABLED' COMMENT '启用状态',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3),
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_permission_code (permission_code),
    KEY idx_sys_permission_parent (parent_id),
    KEY idx_sys_permission_type_sort (permission_type, sort_order),
    CONSTRAINT fk_sys_permission_parent FOREIGN KEY (parent_id)
        REFERENCES sys_permission (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_sys_permission_type
        CHECK (permission_type IN ('MENU', 'ACTION')),
    CONSTRAINT chk_sys_permission_status
        CHECK (status IN ('ENABLED', 'DISABLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='系统权限点';

CREATE TABLE IF NOT EXISTS sys_role_permission (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    role_id BIGINT UNSIGNED NOT NULL COMMENT '角色',
    permission_id BIGINT UNSIGNED NOT NULL COMMENT '权限点',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_role_permission (role_id, permission_id),
    KEY idx_sys_role_permission_permission (permission_id),
    CONSTRAINT fk_sys_role_permission_role FOREIGN KEY (role_id)
        REFERENCES sys_role (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_sys_role_permission_permission FOREIGN KEY (permission_id)
        REFERENCES sys_permission (id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='角色权限关联';

CREATE TABLE IF NOT EXISTS auth_refresh_token (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id BIGINT UNSIGNED NOT NULL COMMENT '用户',
    token_hash CHAR(64) NOT NULL COMMENT '刷新令牌SHA-256摘要',
    token_version INT UNSIGNED NOT NULL COMMENT '签发时令牌版本',
    expires_at DATETIME(3) NOT NULL COMMENT '过期时间',
    revoked_at DATETIME(3) NULL COMMENT '撤销时间',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_auth_refresh_token_hash (token_hash),
    KEY idx_auth_refresh_user_state (user_id, revoked_at, expires_at),
    CONSTRAINT fk_auth_refresh_user FOREIGN KEY (user_id)
        REFERENCES sys_user (id) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='刷新令牌';

INSERT INTO sys_permission
    (permission_code, permission_name, permission_type, route_path, sort_order, status)
VALUES
    ('user:manage', '用户管理', 'ACTION', NULL, 10, 'ENABLED'),
    ('role:read', '角色查询', 'ACTION', NULL, 20, 'ENABLED'),
    ('role:permission:update', '角色权限配置', 'ACTION', NULL, 30, 'ENABLED'),
    ('org:manage', '组织关系管理', 'ACTION', NULL, 40, 'ENABLED'),
    ('academic:manage', '考试与学科管理', 'ACTION', NULL, 50, 'ENABLED'),
    ('audit:read', '操作日志查询', 'ACTION', NULL, 60, 'ENABLED'),
    ('statistics:read', '综合统计查询', 'ACTION', NULL, 70, 'ENABLED'),
    ('dashboard:admin', '管理员工作台', 'ACTION', NULL, 80, 'ENABLED'),
    ('dashboard:teacher', '教师工作台', 'ACTION', NULL, 90, 'ENABLED'),
    ('notice:read', '通知阅读', 'ACTION', NULL, 100, 'ENABLED'),
    ('notice:manage', '通知管理', 'ACTION', NULL, 110, 'ENABLED'),
    ('assignment:read', '作业查看', 'ACTION', NULL, 120, 'ENABLED'),
    ('assignment:manage', '作业管理', 'ACTION', NULL, 130, 'ENABLED'),
    ('assignment:grade', '作业批改', 'ACTION', NULL, 140, 'ENABLED'),
    ('assignment:submit', '作业提交', 'ACTION', NULL, 150, 'ENABLED'),
    ('score:manage', '成绩录入与统计', 'ACTION', NULL, 160, 'ENABLED'),
    ('score:read', '个人成绩报告', 'ACTION', NULL, 170, 'ENABLED'),
    ('leave:read', '请假记录查看', 'ACTION', NULL, 180, 'ENABLED'),
    ('leave:submit', '请假提交', 'ACTION', NULL, 190, 'ENABLED'),
    ('leave:cancel', '请假撤销', 'ACTION', NULL, 200, 'ENABLED'),
    ('leave:approve', '请假审批', 'ACTION', NULL, 210, 'ENABLED'),
    ('growth:read', '成长档案查看', 'ACTION', NULL, 220, 'ENABLED'),
    ('growth:manage', '成长档案管理', 'ACTION', NULL, 230, 'ENABLED'),
    ('growth:create', '成长档案创建', 'ACTION', NULL, 240, 'ENABLED'),
    ('message:read', '家校留言查看', 'ACTION', NULL, 250, 'ENABLED'),
    ('message:create', '家校留言发起', 'ACTION', NULL, 260, 'ENABLED'),
    ('message:reply', '家校留言回复', 'ACTION', NULL, 270, 'ENABLED'),
    ('file:upload', '附件上传', 'ACTION', NULL, 280, 'ENABLED'),
    ('file:delete', '临时附件删除', 'ACTION', NULL, 290, 'ENABLED'),
    ('file:download', '附件下载', 'ACTION', NULL, 300, 'ENABLED'),
    ('profile:read', '个人资料查看', 'ACTION', NULL, 310, 'ENABLED'),
    ('profile:update', '个人资料维护', 'ACTION', NULL, 320, 'ENABLED'),

    ('menu:admin:home', '管理员首页', 'MENU', '/admin/home', 10, 'ENABLED'),
    ('menu:admin:statistics', '数据统计中心', 'MENU', '/admin/statistics', 20, 'ENABLED'),
    ('menu:admin:users', '用户账号', 'MENU', '/admin/users', 30, 'ENABLED'),
    ('menu:admin:teachers', '教师管理', 'MENU', '/admin/teachers', 40, 'ENABLED'),
    ('menu:admin:students', '学生管理', 'MENU', '/admin/students', 50, 'ENABLED'),
    ('menu:admin:parents', '家长管理', 'MENU', '/admin/parents', 60, 'ENABLED'),
    ('menu:admin:grades', '年级管理', 'MENU', '/admin/grades', 70, 'ENABLED'),
    ('menu:admin:classes', '班级管理', 'MENU', '/admin/classes', 80, 'ENABLED'),
    ('menu:admin:notices', '通知管理', 'MENU', '/admin/notices', 90, 'ENABLED'),
    ('menu:admin:exams', '考试管理', 'MENU', '/admin/exams', 100, 'ENABLED'),
    ('menu:admin:subjects', '学科管理', 'MENU', '/admin/subjects', 110, 'ENABLED'),
    ('menu:admin:scores', '成绩查询', 'MENU', '/admin/scores', 120, 'ENABLED'),
    ('menu:admin:leaves', '请假记录', 'MENU', '/admin/leaves', 130, 'ENABLED'),
    ('menu:admin:growth', '成长档案', 'MENU', '/admin/growth-records', 140, 'ENABLED'),
    ('menu:admin:messages', '留言审计', 'MENU', '/admin/messages', 150, 'ENABLED'),
    ('menu:admin:operation-logs', '操作日志', 'MENU', '/admin/operation-logs', 160, 'ENABLED'),
    ('menu:admin:teacher-assignments', '教师任课', 'MENU', '/admin/teacher-assignments', 170, 'ENABLED'),
    ('menu:admin:student-classes', '学生分班', 'MENU', '/admin/student-classes', 180, 'ENABLED'),
    ('menu:admin:parent-bindings', '家长绑定', 'MENU', '/admin/parent-bindings', 190, 'ENABLED'),

    ('menu:teacher:home', '教师工作台', 'MENU', '/teacher/home', 10, 'ENABLED'),
    ('menu:teacher:assignments', '作业管理', 'MENU', '/teacher/assignments', 20, 'ENABLED'),
    ('menu:teacher:scores', '成绩管理', 'MENU', '/teacher/scores', 30, 'ENABLED'),
    ('menu:teacher:leaves', '请假审批', 'MENU', '/teacher/leaves', 40, 'ENABLED'),
    ('menu:teacher:growth', '成长档案', 'MENU', '/teacher/growth-records', 50, 'ENABLED'),
    ('menu:teacher:messages', '家校互动', 'MENU', '/teacher/messages', 60, 'ENABLED'),
    ('menu:teacher:notices', '通知管理', 'MENU', '/teacher/notices', 70, 'ENABLED'),
    ('menu:teacher:notices:read', '通知中心', 'MENU', '/teacher/notices/read', 80, 'ENABLED'),

    ('menu:student:home', '学生首页', 'MENU', '/student/home', 10, 'ENABLED'),
    ('menu:student:assignments', '我的作业', 'MENU', '/student/assignments', 20, 'ENABLED'),
    ('menu:student:scores', '我的成绩', 'MENU', '/student/scores', 30, 'ENABLED'),
    ('menu:student:leaves', '我的请假', 'MENU', '/student/leaves', 40, 'ENABLED'),
    ('menu:student:growth', '成长档案', 'MENU', '/student/growth-records', 50, 'ENABLED'),
    ('menu:student:messages', '家校留言', 'MENU', '/student/messages', 60, 'ENABLED'),
    ('menu:student:notices', '校园通知', 'MENU', '/student/notices', 70, 'ENABLED'),

    ('menu:parent:home', '家长首页', 'MENU', '/parent/home', 10, 'ENABLED'),
    ('menu:parent:assignments', '孩子作业', 'MENU', '/parent/assignments', 20, 'ENABLED'),
    ('menu:parent:scores', '孩子成绩', 'MENU', '/parent/scores', 30, 'ENABLED'),
    ('menu:parent:leaves', '请假记录', 'MENU', '/parent/leaves', 40, 'ENABLED'),
    ('menu:parent:growth', '成长档案', 'MENU', '/parent/growth-records', 50, 'ENABLED'),
    ('menu:parent:messages', '家校互动', 'MENU', '/parent/messages', 60, 'ENABLED'),
    ('menu:parent:notices', '校园通知', 'MENU', '/parent/notices', 70, 'ENABLED'),

    ('menu:settings', '设置', 'MENU', '/settings', 999, 'ENABLED')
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
JOIN sys_permission p ON p.deleted = 0 AND p.status = 'ENABLED'
WHERE r.role_code = 'ADMIN'
  AND NOT EXISTS (
      SELECT 1 FROM sys_role_permission existing
      WHERE existing.role_id = r.id
  )
  AND p.permission_code IN (
      'user:manage', 'role:read', 'role:permission:update', 'org:manage',
      'academic:manage', 'audit:read', 'statistics:read', 'dashboard:admin',
      'notice:read', 'notice:manage', 'assignment:read', 'score:manage',
      'score:read', 'leave:read', 'growth:read', 'growth:manage',
      'message:read', 'file:upload', 'file:delete', 'file:download',
      'profile:read', 'profile:update',
      'menu:admin:home', 'menu:admin:statistics', 'menu:admin:users',
      'menu:admin:teachers', 'menu:admin:students', 'menu:admin:parents',
      'menu:admin:grades', 'menu:admin:classes', 'menu:admin:notices',
      'menu:admin:exams', 'menu:admin:subjects', 'menu:admin:scores',
      'menu:admin:leaves', 'menu:admin:growth', 'menu:admin:messages',
      'menu:admin:operation-logs', 'menu:admin:teacher-assignments',
      'menu:admin:student-classes', 'menu:admin:parent-bindings',
      'menu:settings'
  )
ON DUPLICATE KEY UPDATE permission_id = VALUES(permission_id);

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role r
JOIN sys_permission p ON p.deleted = 0 AND p.status = 'ENABLED'
WHERE r.role_code = 'TEACHER'
  AND NOT EXISTS (
      SELECT 1 FROM sys_role_permission existing
      WHERE existing.role_id = r.id
  )
  AND p.permission_code IN (
      'dashboard:teacher', 'notice:read', 'notice:manage', 'assignment:read',
      'assignment:manage', 'assignment:grade', 'score:manage', 'leave:approve',
      'growth:manage', 'growth:create', 'message:read', 'message:reply',
      'file:upload', 'file:delete', 'file:download', 'profile:read', 'profile:update',
      'menu:teacher:home', 'menu:teacher:assignments', 'menu:teacher:scores',
      'menu:teacher:leaves', 'menu:teacher:growth', 'menu:teacher:messages',
      'menu:teacher:notices', 'menu:teacher:notices:read', 'menu:settings'
  )
ON DUPLICATE KEY UPDATE permission_id = VALUES(permission_id);

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role r
JOIN sys_permission p ON p.deleted = 0 AND p.status = 'ENABLED'
WHERE r.role_code = 'STUDENT'
  AND NOT EXISTS (
      SELECT 1 FROM sys_role_permission existing
      WHERE existing.role_id = r.id
  )
  AND p.permission_code IN (
      'notice:read', 'assignment:read', 'assignment:submit', 'score:read',
      'leave:read', 'leave:submit', 'leave:cancel', 'growth:read',
      'message:read', 'message:create', 'message:reply', 'file:upload',
      'file:delete', 'file:download', 'profile:read', 'profile:update',
      'menu:student:home', 'menu:student:assignments', 'menu:student:scores',
      'menu:student:leaves', 'menu:student:growth', 'menu:student:messages',
      'menu:student:notices', 'menu:settings'
  )
ON DUPLICATE KEY UPDATE permission_id = VALUES(permission_id);

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role r
JOIN sys_permission p ON p.deleted = 0 AND p.status = 'ENABLED'
WHERE r.role_code = 'PARENT'
  AND NOT EXISTS (
      SELECT 1 FROM sys_role_permission existing
      WHERE existing.role_id = r.id
  )
  AND p.permission_code IN (
      'notice:read', 'assignment:read', 'score:read', 'leave:read',
      'growth:read', 'message:read', 'message:create', 'message:reply',
      'file:download', 'profile:read', 'profile:update',
      'menu:parent:home', 'menu:parent:assignments', 'menu:parent:scores',
      'menu:parent:leaves', 'menu:parent:growth', 'menu:parent:messages',
      'menu:parent:notices', 'menu:settings'
  )
ON DUPLICATE KEY UPDATE permission_id = VALUES(permission_id);
