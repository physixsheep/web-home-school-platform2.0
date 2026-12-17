package com.homeschool.platform.module.attendance.mapper;

import com.homeschool.platform.module.attendance.vo.AttendanceClassSummaryVO;
import com.homeschool.platform.module.attendance.vo.AttendanceDayVO;
import com.homeschool.platform.module.attendance.vo.AttendanceEntryRowVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface AttendanceQueryMapper {

    @Select("""
            SELECT student.id AS student_id,
                   user.real_name AS student_name,
                   student.student_no,
                   attendance.status,
                   attendance.remark,
                   CASE WHEN attendance.id IS NULL THEN FALSE ELSE TRUE END AS recorded
            FROM student_class relation
            JOIN student student
              ON student.id = relation.student_id AND student.deleted = 0
            JOIN sys_user user
              ON user.id = student.user_id AND user.deleted = 0
            LEFT JOIN attendance attendance
              ON attendance.student_id = student.id
             AND attendance.attendance_date = #{attendanceDate}
             AND attendance.deleted = 0
            WHERE relation.class_id = #{classId}
              AND relation.status = 'CURRENT'
              AND relation.deleted = 0
            ORDER BY student.student_no
            """)
    List<AttendanceEntryRowVO> selectEntryRows(
            @Param("classId") Long classId,
            @Param("attendanceDate") LocalDate attendanceDate);

    @Select("""
            SELECT attendance.attendance_date AS date,
                   attendance.status,
                   attendance.remark
            FROM attendance
            WHERE attendance.student_id = #{studentId}
              AND attendance.attendance_date BETWEEN #{fromDate} AND #{toDate}
              AND attendance.deleted = 0
            ORDER BY attendance.attendance_date
            """)
    List<AttendanceDayVO> selectMonthDays(
            @Param("studentId") Long studentId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Select("""
            SELECT student.id AS student_id,
                   user.real_name AS student_name,
                   student.student_no,
                   COALESCE(SUM(CASE WHEN attendance.status = 'NORMAL' THEN 1 ELSE 0 END), 0)
                       AS normal_count,
                   COALESCE(SUM(CASE WHEN attendance.status = 'LATE' THEN 1 ELSE 0 END), 0)
                       AS late_count,
                   COALESCE(SUM(CASE WHEN attendance.status = 'EARLY_LEAVE' THEN 1 ELSE 0 END), 0)
                       AS early_leave_count,
                   COALESCE(SUM(CASE WHEN attendance.status = 'ABSENT' THEN 1 ELSE 0 END), 0)
                       AS absent_count,
                   COALESCE(SUM(CASE WHEN attendance.status = 'LEAVE' THEN 1 ELSE 0 END), 0)
                       AS leave_count,
                   COUNT(attendance.id) AS recorded_count
            FROM student_class relation
            JOIN student student
              ON student.id = relation.student_id AND student.deleted = 0
            JOIN sys_user user
              ON user.id = student.user_id AND user.deleted = 0
            LEFT JOIN attendance attendance
              ON attendance.student_id = student.id
             AND attendance.attendance_date BETWEEN #{fromDate} AND #{toDate}
             AND attendance.deleted = 0
            WHERE relation.class_id = #{classId}
              AND relation.status = 'CURRENT'
              AND relation.deleted = 0
            GROUP BY student.id, user.real_name, student.student_no
            ORDER BY student.student_no
            """)
    List<AttendanceClassSummaryVO> selectClassSummary(
            @Param("classId") Long classId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);
}
