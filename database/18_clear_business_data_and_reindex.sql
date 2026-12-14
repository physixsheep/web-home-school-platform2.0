USE home_school_platform;

SET NAMES utf8mb4;
SET @id_offset = 1000000;
SET FOREIGN_KEY_CHECKS = 0;

START TRANSACTION;

-- 清空业务记录，保留账号、角色、年级、班级、人员档案及关联关系。
DELETE FROM assignment_comment;
DELETE FROM assignment_submission;
DELETE FROM assignment;
DELETE FROM score;
DELETE FROM examination;
DELETE FROM notice_read;
DELETE FROM notice;
DELETE FROM leave_request;
DELETE FROM growth_record;
DELETE FROM message_reply;
DELETE FROM interaction_message;
DELETE FROM file_attachment;
DELETE FROM operation_log;

-- 建立现有主键到连续编号的映射。
DROP TEMPORARY TABLE IF EXISTS map_sys_user;
CREATE TEMPORARY TABLE map_sys_user AS
SELECT id AS old_id, ROW_NUMBER() OVER (ORDER BY id) AS new_id
FROM sys_user;

DROP TEMPORARY TABLE IF EXISTS map_sys_role;
CREATE TEMPORARY TABLE map_sys_role AS
SELECT id AS old_id, ROW_NUMBER() OVER (ORDER BY id) AS new_id
FROM sys_role;

DROP TEMPORARY TABLE IF EXISTS map_sys_user_role;
CREATE TEMPORARY TABLE map_sys_user_role AS
SELECT id AS old_id, ROW_NUMBER() OVER (ORDER BY id) AS new_id
FROM sys_user_role;

DROP TEMPORARY TABLE IF EXISTS map_grade;
CREATE TEMPORARY TABLE map_grade AS
SELECT id AS old_id, ROW_NUMBER() OVER (ORDER BY id) AS new_id
FROM grade;

DROP TEMPORARY TABLE IF EXISTS map_school_class;
CREATE TEMPORARY TABLE map_school_class AS
SELECT id AS old_id, ROW_NUMBER() OVER (ORDER BY id) AS new_id
FROM school_class;

DROP TEMPORARY TABLE IF EXISTS map_subject;
CREATE TEMPORARY TABLE map_subject AS
SELECT id AS old_id, ROW_NUMBER() OVER (ORDER BY id) AS new_id
FROM subject;

DROP TEMPORARY TABLE IF EXISTS map_teacher;
CREATE TEMPORARY TABLE map_teacher AS
SELECT id AS old_id, ROW_NUMBER() OVER (ORDER BY id) AS new_id
FROM teacher;

DROP TEMPORARY TABLE IF EXISTS map_student;
CREATE TEMPORARY TABLE map_student AS
SELECT id AS old_id, ROW_NUMBER() OVER (ORDER BY id) AS new_id
FROM student;

DROP TEMPORARY TABLE IF EXISTS map_parent;
CREATE TEMPORARY TABLE map_parent AS
SELECT id AS old_id, ROW_NUMBER() OVER (ORDER BY id) AS new_id
FROM parent;

DROP TEMPORARY TABLE IF EXISTS map_parent_student;
CREATE TEMPORARY TABLE map_parent_student AS
SELECT id AS old_id, ROW_NUMBER() OVER (ORDER BY id) AS new_id
FROM parent_student;

DROP TEMPORARY TABLE IF EXISTS map_teacher_class;
CREATE TEMPORARY TABLE map_teacher_class AS
SELECT id AS old_id, ROW_NUMBER() OVER (ORDER BY id) AS new_id
FROM teacher_class;

DROP TEMPORARY TABLE IF EXISTS map_student_class;
CREATE TEMPORARY TABLE map_student_class AS
SELECT id AS old_id, ROW_NUMBER() OVER (ORDER BY id) AS new_id
FROM student_class;

-- 先把所有主键和外键临时迁移到高位区，避免连续编号替换时发生唯一键冲突。
UPDATE sys_user_role ur
JOIN map_sys_user mu ON ur.user_id = mu.old_id
JOIN map_sys_role mr ON ur.role_id = mr.old_id
SET ur.user_id = mu.new_id + @id_offset,
    ur.role_id = mr.new_id + @id_offset;

UPDATE sys_user_role ur
JOIN map_sys_user mc ON ur.created_by = mc.old_id
SET ur.created_by = mc.new_id + @id_offset;

UPDATE parent_student ps
JOIN map_parent mp ON ps.parent_id = mp.old_id
JOIN map_student ms ON ps.student_id = ms.old_id
LEFT JOIN map_sys_user mv ON ps.verified_by = mv.old_id
SET ps.parent_id = mp.new_id + @id_offset,
    ps.student_id = ms.new_id + @id_offset,
    ps.verified_by = IF(ps.verified_by IS NULL, NULL, mv.new_id + @id_offset);

UPDATE teacher t
JOIN map_sys_user mu ON t.user_id = mu.old_id
SET t.user_id = mu.new_id + @id_offset;

UPDATE student s
JOIN map_sys_user mu ON s.user_id = mu.old_id
SET s.user_id = mu.new_id + @id_offset;

UPDATE parent p
JOIN map_sys_user mu ON p.user_id = mu.old_id
SET p.user_id = mu.new_id + @id_offset;

UPDATE student_class sc
JOIN map_student ms ON sc.student_id = ms.old_id
JOIN map_school_class mc ON sc.class_id = mc.old_id
SET sc.student_id = ms.new_id + @id_offset,
    sc.class_id = mc.new_id + @id_offset;

UPDATE teacher_class tc
JOIN map_teacher mt ON tc.teacher_id = mt.old_id
JOIN map_school_class mc ON tc.class_id = mc.old_id
LEFT JOIN map_subject msub ON tc.subject_id = msub.old_id
SET tc.teacher_id = mt.new_id + @id_offset,
    tc.class_id = mc.new_id + @id_offset,
    tc.subject_id = IF(tc.subject_id IS NULL, NULL, msub.new_id + @id_offset);

UPDATE school_class c
JOIN map_grade mg ON c.grade_id = mg.old_id
SET c.grade_id = mg.new_id + @id_offset;

UPDATE sys_user_role ur
JOIN map_sys_user_role m ON ur.id = m.old_id
SET ur.id = m.new_id + @id_offset;

UPDATE parent_student ps
JOIN map_parent_student m ON ps.id = m.old_id
SET ps.id = m.new_id + @id_offset;

UPDATE student_class sc
JOIN map_student_class m ON sc.id = m.old_id
SET sc.id = m.new_id + @id_offset;

UPDATE teacher_class tc
JOIN map_teacher_class m ON tc.id = m.old_id
SET tc.id = m.new_id + @id_offset;

UPDATE teacher t
JOIN map_teacher m ON t.id = m.old_id
SET t.id = m.new_id + @id_offset;

UPDATE student s
JOIN map_student m ON s.id = m.old_id
SET s.id = m.new_id + @id_offset;

UPDATE parent p
JOIN map_parent m ON p.id = m.old_id
SET p.id = m.new_id + @id_offset;

UPDATE school_class c
JOIN map_school_class m ON c.id = m.old_id
SET c.id = m.new_id + @id_offset;

UPDATE sys_user u
JOIN map_sys_user m ON u.id = m.old_id
SET u.id = m.new_id + @id_offset;

UPDATE sys_role r
JOIN map_sys_role m ON r.id = m.old_id
SET r.id = m.new_id + @id_offset;

UPDATE grade g
JOIN map_grade m ON g.id = m.old_id
SET g.id = m.new_id + @id_offset;

UPDATE subject sub
JOIN map_subject m ON sub.id = m.old_id
SET sub.id = m.new_id + @id_offset;

-- 删除临时高位偏移，得到从 1 开始的连续编号。
UPDATE sys_user_role
SET id = id - @id_offset,
    user_id = user_id - @id_offset,
    role_id = role_id - @id_offset,
    created_by = IF(created_by IS NULL, NULL, created_by - @id_offset);

UPDATE parent_student
SET id = id - @id_offset,
    parent_id = parent_id - @id_offset,
    student_id = student_id - @id_offset,
    verified_by = IF(verified_by IS NULL, NULL, verified_by - @id_offset);

UPDATE student_class
SET id = id - @id_offset,
    student_id = student_id - @id_offset,
    class_id = class_id - @id_offset;

UPDATE teacher_class
SET id = id - @id_offset,
    teacher_id = teacher_id - @id_offset,
    class_id = class_id - @id_offset,
    subject_id = IF(subject_id IS NULL, NULL, subject_id - @id_offset);

UPDATE teacher
SET id = id - @id_offset,
    user_id = user_id - @id_offset;

UPDATE student
SET id = id - @id_offset,
    user_id = user_id - @id_offset;

UPDATE parent
SET id = id - @id_offset,
    user_id = user_id - @id_offset;

UPDATE school_class
SET id = id - @id_offset,
    grade_id = grade_id - @id_offset;

UPDATE sys_user
SET id = id - @id_offset,
    avatar_file_id = NULL;

UPDATE sys_role SET id = id - @id_offset;
UPDATE grade SET id = id - @id_offset;
UPDATE subject SET id = id - @id_offset;

COMMIT;

SET FOREIGN_KEY_CHECKS = 1;

-- 根据每张表当前最大 ID 重新设置 AUTO_INCREMENT。
DROP PROCEDURE IF EXISTS reset_home_school_auto_increment;

DELIMITER $$

CREATE PROCEDURE reset_home_school_auto_increment()
BEGIN
    DECLARE done INT DEFAULT 0;
    DECLARE table_name_value VARCHAR(64);
    DECLARE table_cursor CURSOR FOR
        SELECT TABLE_NAME
        FROM information_schema.TABLES
        WHERE TABLE_SCHEMA = 'home_school_platform'
          AND TABLE_TYPE = 'BASE TABLE';
    DECLARE CONTINUE HANDLER FOR NOT FOUND SET done = 1;

    OPEN table_cursor;
    table_loop: LOOP
        FETCH table_cursor INTO table_name_value;
        IF done = 1 THEN
            LEAVE table_loop;
        END IF;

        SET @next_id = 1;
        SET @sql = CONCAT(
            'SELECT COALESCE(MAX(id), 0) + 1 INTO @next_id FROM `',
            table_name_value,
            '`'
        );
        PREPARE statement_to_run FROM @sql;
        EXECUTE statement_to_run;
        DEALLOCATE PREPARE statement_to_run;

        SET @sql = CONCAT(
            'ALTER TABLE `',
            table_name_value,
            '` AUTO_INCREMENT = ',
            @next_id
        );
        PREPARE statement_to_run FROM @sql;
        EXECUTE statement_to_run;
        DEALLOCATE PREPARE statement_to_run;
    END LOOP;
    CLOSE table_cursor;
END$$

DELIMITER ;

CALL reset_home_school_auto_increment();
DROP PROCEDURE reset_home_school_auto_increment;
