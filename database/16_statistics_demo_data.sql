USE home_school_platform;

SET NAMES utf8mb4;

-- 扩展为九门学科，供每个年级的九位任课教师使用。
INSERT INTO subject
    (id, subject_code, subject_name, default_full_score, sort_order, status)
VALUES
    (1, 'CHINESE', '语文', 150.00, 1, 'ENABLED'),
    (2, 'MATH', '数学', 150.00, 2, 'ENABLED'),
    (3, 'ENGLISH', '英语', 150.00, 3, 'ENABLED'),
    (4, 'PHYSICS', '物理', 100.00, 4, 'ENABLED'),
    (5, 'CHEMISTRY', '化学', 100.00, 5, 'ENABLED'),
    (6, 'BIOLOGY', '生物', 100.00, 6, 'ENABLED'),
    (7, 'POLITICS', '政治', 100.00, 7, 'ENABLED'),
    (8, 'HISTORY', '历史', 100.00, 8, 'ENABLED'),
    (9, 'GEOGRAPHY', '地理', 100.00, 9, 'ENABLED')
ON DUPLICATE KEY UPDATE
    subject_name = VALUES(subject_name),
    default_full_score = VALUES(default_full_score),
    sort_order = VALUES(sort_order),
    status = VALUES(status),
    deleted = 0;

-- 将基础演示班级并入正式的三年级十五班数据，保证每个班恰好 40 人。
UPDATE school_class
SET class_name = '1班',
    academic_year = '2026-2027',
    graduation_year = 2029,
    status = 'ENABLED',
    deleted = 0
WHERE id = 1 AND grade_id = 1 AND class_name = '1班';

DROP PROCEDURE IF EXISTS seed_statistics_demo;

DELIMITER $$

CREATE PROCEDURE seed_statistics_demo()
BEGIN
    DECLARE v_grade INT DEFAULT 1;
    DECLARE v_class INT DEFAULT 1;
    DECLARE v_student_no_index INT DEFAULT 1;
    DECLARE v_teacher_index INT DEFAULT 1;
    DECLARE v_grade_id BIGINT UNSIGNED;
    DECLARE v_class_id BIGINT UNSIGNED;
    DECLARE v_user_id BIGINT UNSIGNED;
    DECLARE v_teacher_id BIGINT UNSIGNED;
    DECLARE v_student_id BIGINT UNSIGNED;
    DECLARE v_parent_id BIGINT UNSIGNED;
    DECLARE v_subject_id BIGINT UNSIGNED;
    DECLARE v_grade_name VARCHAR(30);
    DECLARE v_class_name VARCHAR(50);
    DECLARE v_username VARCHAR(50);
    DECLARE v_real_name VARCHAR(50);
    DECLARE v_specialty VARCHAR(100);
    DECLARE v_subject_code VARCHAR(30);
    DECLARE v_role_teacher BIGINT UNSIGNED;
    DECLARE v_role_student BIGINT UNSIGNED;
    DECLARE v_role_parent BIGINT UNSIGNED;

    SELECT id INTO v_role_teacher FROM sys_role WHERE role_code = 'TEACHER' LIMIT 1;
    SELECT id INTO v_role_student FROM sys_role WHERE role_code = 'STUDENT' LIMIT 1;
    SELECT id INTO v_role_parent FROM sys_role WHERE role_code = 'PARENT' LIMIT 1;

    -- 创建高一、高二、高三及其五个班级。
    SET v_grade = 1;
    grade_loop: LOOP
        SET v_grade_name = ELT(v_grade, '高一', '高二', '高三');

        INSERT INTO grade (grade_name, grade_level, sort_order, status, deleted)
        VALUES (v_grade_name, v_grade, v_grade, 'ENABLED', 0)
        ON DUPLICATE KEY UPDATE
            grade_level = VALUES(grade_level),
            sort_order = VALUES(sort_order),
            status = 'ENABLED',
            deleted = 0;

        SELECT id INTO v_grade_id
        FROM grade
        WHERE grade_name = v_grade_name AND deleted = 0
        LIMIT 1;

        SET v_class = 1;
        class_loop: LOOP
            SET v_class_name = CONCAT(v_class, '班');

            INSERT INTO school_class
                (grade_id, class_name, academic_year, graduation_year, status, deleted)
            VALUES
                (v_grade_id, v_class_name, '2026-2027', 2030 - v_grade, 'ENABLED', 0)
            ON DUPLICATE KEY UPDATE
                graduation_year = VALUES(graduation_year),
                status = 'ENABLED',
                deleted = 0;

            IF v_class = 5 THEN
                LEAVE class_loop;
            END IF;
            SET v_class = v_class + 1;
        END LOOP;

        IF v_grade = 3 THEN
            LEAVE grade_loop;
        END IF;
        SET v_grade = v_grade + 1;
    END LOOP;

    -- 每个年级九位教师，覆盖语文、数学、英语及六门等级考学科。
    SET v_grade = 1;
    teacher_grade_loop: LOOP
        SET v_grade_name = ELT(v_grade, '高一', '高二', '高三');
        SET v_teacher_index = 1;

        teacher_loop: LOOP
            IF v_grade = 1 AND v_teacher_index = 1 THEN
                SET v_username = 'teacher01';
            ELSE
                SET v_username = CONCAT(
                    'teacher_g', v_grade, '_', LPAD(v_teacher_index, 2, '0')
                );
            END IF;

            SET v_real_name = CONCAT(v_grade_name, '教师', v_teacher_index);
            SET v_subject_code = CASE v_teacher_index
                WHEN 1 THEN 'MATH'
                WHEN 2 THEN 'CHINESE'
                WHEN 3 THEN 'ENGLISH'
                WHEN 4 THEN 'PHYSICS'
                WHEN 5 THEN 'CHEMISTRY'
                WHEN 6 THEN 'BIOLOGY'
                WHEN 7 THEN 'POLITICS'
                WHEN 8 THEN 'HISTORY'
                ELSE 'GEOGRAPHY'
            END;
            SET v_specialty = CASE v_teacher_index
                WHEN 1 THEN '数学'
                WHEN 2 THEN '语文'
                WHEN 3 THEN '英语'
                WHEN 4 THEN '物理'
                WHEN 5 THEN '化学'
                WHEN 6 THEN '生物'
                WHEN 7 THEN '政治'
                WHEN 8 THEN '历史'
                ELSE '地理'
            END;

            INSERT INTO sys_user
                (username, password_hash, real_name, phone, email, status, token_version)
            VALUES
                (
                    v_username,
                    '$2b$10$lZiHnWMxjfLiju9g9npTiuWvEwMxzmJkfup9BY5b96vk9Rvdeh88C',
                    v_real_name,
                    NULL,
                    CONCAT(v_username, '@example.test'),
                    'ENABLED',
                    0
                )
            ON DUPLICATE KEY UPDATE
                real_name = VALUES(real_name),
                status = 'ENABLED',
                deleted = 0;

            SELECT id INTO v_user_id
            FROM sys_user
            WHERE username = v_username
            LIMIT 1;

            INSERT INTO sys_user_role (user_id, role_id, created_by)
            SELECT v_user_id, v_role_teacher, 1
            FROM DUAL
            WHERE NOT EXISTS (
                SELECT 1 FROM sys_user_role
                WHERE user_id = v_user_id AND role_id = v_role_teacher
            );

            INSERT INTO teacher
                (user_id, employee_no, gender, title, specialty, hire_date,
                 office_phone, status, deleted)
            VALUES
                (
                    v_user_id,
                    IF(
                        v_grade = 1 AND v_teacher_index = 1,
                        'T2026001',
                        CONCAT(
                            'T2026G', v_grade, 'T', LPAD(v_teacher_index, 2, '0')
                        )
                    ),
                    IF(MOD(v_teacher_index, 2) = 1, 'MALE', 'FEMALE'),
                    '一级教师',
                    v_specialty,
                    '2020-09-01',
                    NULL,
                    'ACTIVE',
                    0
                )
            ON DUPLICATE KEY UPDATE
                employee_no = VALUES(employee_no),
                gender = VALUES(gender),
                title = VALUES(title),
                specialty = VALUES(specialty),
                status = 'ACTIVE',
                deleted = 0;

            IF v_teacher_index = 9 THEN
                LEAVE teacher_loop;
            END IF;
            SET v_teacher_index = v_teacher_index + 1;
        END LOOP;

        IF v_grade = 3 THEN
            LEAVE teacher_grade_loop;
        END IF;
        SET v_grade = v_grade + 1;
    END LOOP;

    -- 每班 40 名学生，每名学生对应一个独立家长账号。
    SET v_grade = 1;
    student_grade_loop: LOOP
        SET v_grade_name = ELT(v_grade, '高一', '高二', '高三');

        SET v_class = 1;
        student_class_loop: LOOP
            SET v_class_name = CONCAT(v_class, '班');

            SELECT c.id INTO v_class_id
            FROM school_class c
            JOIN grade g ON g.id = c.grade_id AND g.deleted = 0
            WHERE g.grade_name = v_grade_name
              AND c.class_name = v_class_name
              AND c.academic_year = '2026-2027'
              AND c.deleted = 0
            LIMIT 1;

            SET v_student_no_index = 1;
            student_loop: LOOP
                IF v_grade = 1 AND v_class = 1 AND v_student_no_index = 40 THEN
                    SET v_username = 'student01';
                ELSE
                    SET v_username = CONCAT(
                        'student_g', v_grade,
                        '_c', v_class,
                        '_', LPAD(v_student_no_index, 2, '0')
                    );
                END IF;
                SET v_real_name = CONCAT(
                    v_grade_name, v_class_name, '学生', v_student_no_index
                );

                INSERT INTO sys_user
                    (username, password_hash, real_name, phone, email, status, token_version)
                VALUES
                    (
                        v_username,
                        '$2b$10$Rhip7F8q/faBUdLHDdUE0uxTxJNkoSSVdqersVqEJdx/cL88fatpm',
                        v_real_name,
                        NULL,
                        CONCAT(v_username, '@example.test'),
                        'ENABLED',
                        0
                    )
                ON DUPLICATE KEY UPDATE
                    real_name = VALUES(real_name),
                    status = 'ENABLED',
                    deleted = 0;

                SELECT id INTO v_user_id
                FROM sys_user
                WHERE username = v_username
                LIMIT 1;

                INSERT INTO sys_user_role (user_id, role_id, created_by)
                SELECT v_user_id, v_role_student, 1
                FROM DUAL
                WHERE NOT EXISTS (
                    SELECT 1 FROM sys_user_role
                    WHERE user_id = v_user_id AND role_id = v_role_student
                );

                INSERT INTO student
                    (user_id, student_no, gender, birth_date, enrollment_date,
                     status, deleted)
                VALUES
                    (
                        v_user_id,
                        IF(
                            v_grade = 1 AND v_class = 1 AND v_student_no_index = 40,
                            'S2026001',
                            CONCAT(
                                'S2026G', v_grade,
                                'C', v_class,
                                'S', LPAD(v_student_no_index, 2, '0')
                            )
                        ),
                        IF(MOD(v_student_no_index, 2) = 1, 'MALE', 'FEMALE'),
                        DATE(CONCAT(2011 - v_grade, '-06-15')),
                        DATE(CONCAT(2027 - v_grade, '-09-01')),
                        'ACTIVE',
                        0
                    )
                ON DUPLICATE KEY UPDATE
                    student_no = VALUES(student_no),
                    gender = VALUES(gender),
                    birth_date = VALUES(birth_date),
                    enrollment_date = VALUES(enrollment_date),
                    status = 'ACTIVE',
                    deleted = 0;

                SELECT id INTO v_student_id
                FROM student
                WHERE user_id = v_user_id AND deleted = 0
                LIMIT 1;

                INSERT INTO student_class
                    (student_id, class_id, start_date, end_date, status, deleted)
                VALUES
                    (v_student_id, v_class_id, '2026-09-01', NULL, 'CURRENT', 0)
                ON DUPLICATE KEY UPDATE
                    end_date = NULL,
                    status = 'CURRENT',
                    deleted = 0;

                IF v_grade = 1 AND v_class = 1 AND v_student_no_index = 40 THEN
                    SET v_username = 'parent01';
                ELSE
                    SET v_username = CONCAT(
                        'parent_g', v_grade,
                        '_c', v_class,
                        '_', LPAD(v_student_no_index, 2, '0')
                    );
                END IF;
                SET v_real_name = CONCAT(
                    v_grade_name, v_class_name, '学生', v_student_no_index, '家长'
                );

                INSERT INTO sys_user
                    (username, password_hash, real_name, phone, email, status, token_version)
                VALUES
                    (
                        v_username,
                        '$2b$10$EuVaTEOXdzjy7DhbtMy/YebsAV1uD15AIBjFR94.N6l7K2rIJQSSq',
                        v_real_name,
                        NULL,
                        CONCAT(v_username, '@example.test'),
                        'ENABLED',
                        0
                    )
                ON DUPLICATE KEY UPDATE
                    real_name = VALUES(real_name),
                    status = 'ENABLED',
                    deleted = 0;

                SELECT id INTO v_user_id
                FROM sys_user
                WHERE username = v_username
                LIMIT 1;

                INSERT INTO sys_user_role (user_id, role_id, created_by)
                SELECT v_user_id, v_role_parent, 1
                FROM DUAL
                WHERE NOT EXISTS (
                    SELECT 1 FROM sys_user_role
                    WHERE user_id = v_user_id AND role_id = v_role_parent
                );

                INSERT INTO parent
                    (user_id, gender, occupation, emergency_contact, status, deleted)
                VALUES
                    (
                        v_user_id,
                        IF(MOD(v_student_no_index, 2) = 1, 'FEMALE', 'MALE'),
                        '家长',
                        NULL,
                        'ACTIVE',
                        0
                    )
                ON DUPLICATE KEY UPDATE
                    gender = VALUES(gender),
                    occupation = VALUES(occupation),
                    status = 'ACTIVE',
                    deleted = 0;

                SELECT id INTO v_parent_id
                FROM parent
                WHERE user_id = v_user_id AND deleted = 0
                LIMIT 1;

                INSERT INTO parent_student
                    (parent_id, student_id, relationship, is_primary, status,
                     verified_by, verified_at)
                VALUES
                    (v_parent_id, v_student_id, 'GUARDIAN', 1, 'ACTIVE',
                     1, CURRENT_TIMESTAMP(3))
                ON DUPLICATE KEY UPDATE
                    relationship = VALUES(relationship),
                    is_primary = 1,
                    status = 'ACTIVE',
                    verified_by = 1,
                    verified_at = VALUES(verified_at);

                IF v_student_no_index = 40 THEN
                    LEAVE student_loop;
                END IF;
                SET v_student_no_index = v_student_no_index + 1;
            END LOOP;

            IF v_class = 5 THEN
                LEAVE student_class_loop;
            END IF;
            SET v_class = v_class + 1;
        END LOOP;

        IF v_grade = 3 THEN
            LEAVE student_grade_loop;
        END IF;
        SET v_grade = v_grade + 1;
    END LOOP;

    -- 同一年级九位教师均任教该年级所有五个班。
    -- 每班另从这九位教师中指定一位班主任，不增加教师总数。
    SET v_grade = 1;
    relation_grade_loop: LOOP
        SET v_class = 1;
        relation_class_loop: LOOP
            SELECT c.id INTO v_class_id
            FROM school_class c
            JOIN grade g ON g.id = c.grade_id AND g.deleted = 0
            WHERE g.grade_level = v_grade
              AND c.academic_year = '2026-2027'
              AND c.deleted = 0
              AND c.class_name = CONCAT(v_class, '班')
            LIMIT 1;

            SET v_teacher_index = 1;
            relation_teacher_loop: LOOP
                IF v_grade = 1 AND v_teacher_index = 1 THEN
                    SET v_username = 'teacher01';
                ELSE
                    SET v_username = CONCAT(
                        'teacher_g', v_grade, '_', LPAD(v_teacher_index, 2, '0')
                    );
                END IF;

                SELECT t.id INTO v_teacher_id
                FROM teacher t
                JOIN sys_user u ON u.id = t.user_id AND u.deleted = 0
                WHERE u.username = v_username AND t.deleted = 0
                LIMIT 1;

                SET v_subject_code = CASE v_teacher_index
                    WHEN 1 THEN 'MATH'
                    WHEN 2 THEN 'CHINESE'
                    WHEN 3 THEN 'ENGLISH'
                    WHEN 4 THEN 'PHYSICS'
                    WHEN 5 THEN 'CHEMISTRY'
                    WHEN 6 THEN 'BIOLOGY'
                    WHEN 7 THEN 'POLITICS'
                    WHEN 8 THEN 'HISTORY'
                    ELSE 'GEOGRAPHY'
                END;

                SELECT id INTO v_subject_id
                FROM subject
                WHERE subject_code = v_subject_code AND deleted = 0
                LIMIT 1;

                IF NOT EXISTS (
                    SELECT 1 FROM teacher_class
                    WHERE teacher_id = v_teacher_id
                      AND class_id = v_class_id
                      AND subject_id = v_subject_id
                      AND relation_type = 'SUBJECT'
                      AND status = 'ACTIVE'
                      AND deleted = 0
                ) THEN
                    INSERT INTO teacher_class
                        (teacher_id, class_id, subject_id, relation_type,
                         start_date, end_date, status, deleted)
                    VALUES
                        (v_teacher_id, v_class_id, v_subject_id, 'SUBJECT',
                         '2026-09-01', NULL, 'ACTIVE', 0);
                END IF;

                IF v_teacher_index = v_class AND NOT EXISTS (
                    SELECT 1 FROM teacher_class
                    WHERE teacher_id = v_teacher_id
                      AND class_id = v_class_id
                      AND relation_type = 'HOMEROOM'
                      AND status = 'ACTIVE'
                      AND deleted = 0
                ) THEN
                    INSERT INTO teacher_class
                        (teacher_id, class_id, subject_id, relation_type,
                         start_date, end_date, status, deleted)
                    VALUES
                        (v_teacher_id, v_class_id, NULL, 'HOMEROOM',
                         '2026-09-01', NULL, 'ACTIVE', 0);
                END IF;

                IF v_teacher_index = 9 THEN
                    LEAVE relation_teacher_loop;
                END IF;
                SET v_teacher_index = v_teacher_index + 1;
            END LOOP;

            IF v_class = 5 THEN
                LEAVE relation_class_loop;
            END IF;
            SET v_class = v_class + 1;
        END LOOP;

        IF v_grade = 3 THEN
            LEAVE relation_grade_loop;
        END IF;
        SET v_grade = v_grade + 1;
    END LOOP;
END$$

DELIMITER ;

CALL seed_statistics_demo();
DROP PROCEDURE seed_statistics_demo;

-- 初始化结果校验：应始终为 3 个年级、15 个班、600 名学生、
-- 600 名家长、27 名教师，并且每个班均有 40 名学生和 9 位不同教师。
SELECT
    (SELECT COUNT(*) FROM grade WHERE deleted = 0 AND status = 'ENABLED')
        AS grade_count,
    (SELECT COUNT(*) FROM school_class WHERE deleted = 0 AND status = 'ENABLED')
        AS class_count,
    (SELECT COUNT(*) FROM student WHERE deleted = 0 AND status = 'ACTIVE')
        AS student_count,
    (SELECT COUNT(*) FROM parent WHERE deleted = 0 AND status = 'ACTIVE')
        AS parent_count,
    (SELECT COUNT(*) FROM teacher WHERE deleted = 0 AND status = 'ACTIVE')
        AS teacher_count;
