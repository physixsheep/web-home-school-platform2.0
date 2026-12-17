package com.homeschool.platform.module.notice.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface NoticeRecipientMapper {

    @Select("""
            SELECT DISTINCT u.id
            FROM sys_user u
            JOIN sys_user_role ur ON ur.user_id = u.id
            JOIN sys_role r ON r.id = ur.role_id
                AND r.deleted = 0 AND r.status = 'ENABLED'
            JOIN sys_role_permission rp ON rp.role_id = r.id
            JOIN sys_permission p ON p.id = rp.permission_id
                AND p.deleted = 0 AND p.status = 'ENABLED'
                AND p.permission_code = 'notice:read'
            WHERE u.deleted = 0 AND u.status = 'ENABLED'
            ORDER BY u.id
            """)
    List<Long> selectAllRecipients();

    @Select("""
            SELECT DISTINCT u.id
            FROM sys_user u
            JOIN sys_user_role ur ON ur.user_id = u.id
            JOIN sys_role r ON r.id = ur.role_id
                AND r.deleted = 0 AND r.status = 'ENABLED'
            JOIN sys_role_permission rp ON rp.role_id = r.id
            JOIN sys_permission p ON p.id = rp.permission_id
                AND p.deleted = 0 AND p.status = 'ENABLED'
                AND p.permission_code = 'notice:read'
            WHERE u.deleted = 0 AND u.status = 'ENABLED'
              AND (
                  COALESCE(r.base_role_code, r.role_code) = 'ADMIN'
                  OR (
                      COALESCE(r.base_role_code, r.role_code) = 'STUDENT'
                      AND EXISTS (
                          SELECT 1
                          FROM student s
                          JOIN student_class sc ON sc.student_id = s.id
                              AND sc.status = 'CURRENT' AND sc.deleted = 0
                          JOIN school_class c ON c.id = sc.class_id
                              AND c.grade_id = #{gradeId} AND c.deleted = 0
                          WHERE s.user_id = u.id AND s.deleted = 0
                      )
                  )
                  OR (
                      COALESCE(r.base_role_code, r.role_code) = 'PARENT'
                      AND EXISTS (
                          SELECT 1
                          FROM parent par
                          JOIN parent_student ps ON ps.parent_id = par.id
                              AND ps.status = 'ACTIVE'
                          JOIN student_class sc ON sc.student_id = ps.student_id
                              AND sc.status = 'CURRENT' AND sc.deleted = 0
                          JOIN school_class c ON c.id = sc.class_id
                              AND c.grade_id = #{gradeId} AND c.deleted = 0
                          WHERE par.user_id = u.id AND par.deleted = 0
                      )
                  )
                  OR (
                      COALESCE(r.base_role_code, r.role_code) = 'TEACHER'
                      AND EXISTS (
                          SELECT 1
                          FROM teacher t
                          JOIN teacher_class tc ON tc.teacher_id = t.id
                              AND tc.status = 'ACTIVE' AND tc.deleted = 0
                          JOIN school_class c ON c.id = tc.class_id
                              AND c.grade_id = #{gradeId} AND c.deleted = 0
                          WHERE t.user_id = u.id AND t.deleted = 0
                      )
                  )
              )
            ORDER BY u.id
            """)
    List<Long> selectGradeRecipients(@Param("gradeId") Long gradeId);

    @Select("""
            SELECT DISTINCT u.id
            FROM sys_user u
            JOIN sys_user_role ur ON ur.user_id = u.id
            JOIN sys_role r ON r.id = ur.role_id
                AND r.deleted = 0 AND r.status = 'ENABLED'
            JOIN sys_role_permission rp ON rp.role_id = r.id
            JOIN sys_permission p ON p.id = rp.permission_id
                AND p.deleted = 0 AND p.status = 'ENABLED'
                AND p.permission_code = 'notice:read'
            WHERE u.deleted = 0 AND u.status = 'ENABLED'
              AND (
                  COALESCE(r.base_role_code, r.role_code) = 'ADMIN'
                  OR (
                      COALESCE(r.base_role_code, r.role_code) = 'STUDENT'
                      AND EXISTS (
                          SELECT 1
                          FROM student s
                          JOIN student_class sc ON sc.student_id = s.id
                              AND sc.class_id = #{classId}
                              AND sc.status = 'CURRENT' AND sc.deleted = 0
                          WHERE s.user_id = u.id AND s.deleted = 0
                      )
                  )
                  OR (
                      COALESCE(r.base_role_code, r.role_code) = 'PARENT'
                      AND EXISTS (
                          SELECT 1
                          FROM parent par
                          JOIN parent_student ps ON ps.parent_id = par.id
                              AND ps.status = 'ACTIVE'
                          JOIN student_class sc ON sc.student_id = ps.student_id
                              AND sc.class_id = #{classId}
                              AND sc.status = 'CURRENT' AND sc.deleted = 0
                          WHERE par.user_id = u.id AND par.deleted = 0
                      )
                  )
                  OR (
                      COALESCE(r.base_role_code, r.role_code) = 'TEACHER'
                      AND EXISTS (
                          SELECT 1
                          FROM teacher t
                          JOIN teacher_class tc ON tc.teacher_id = t.id
                              AND tc.class_id = #{classId}
                              AND tc.status = 'ACTIVE' AND tc.deleted = 0
                          WHERE t.user_id = u.id AND t.deleted = 0
                      )
                  )
              )
            ORDER BY u.id
            """)
    List<Long> selectClassRecipients(@Param("classId") Long classId);
}
