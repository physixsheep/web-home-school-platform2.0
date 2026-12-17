package com.homeschool.platform.module.attendance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.homeschool.platform.module.attendance.entity.Attendance;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;

@Mapper
public interface AttendanceMapper extends BaseMapper<Attendance> {

    @Insert("""
            INSERT INTO attendance
                (student_id, class_id, attendance_date, status, remark,
                 recorded_by, leave_request_id)
            VALUES
                (#{studentId}, #{classId}, #{attendanceDate}, #{status},
                 #{remark}, #{recordedBy}, #{leaveRequestId})
            ON DUPLICATE KEY UPDATE
                class_id = VALUES(class_id),
                status = VALUES(status),
                remark = VALUES(remark),
                recorded_by = VALUES(recorded_by),
                leave_request_id = VALUES(leave_request_id),
                deleted = 0
            """)
    int upsert(
            @Param("studentId") Long studentId,
            @Param("classId") Long classId,
            @Param("attendanceDate") LocalDate attendanceDate,
            @Param("status") String status,
            @Param("remark") String remark,
            @Param("recordedBy") Long recordedBy,
            @Param("leaveRequestId") Long leaveRequestId);
}
