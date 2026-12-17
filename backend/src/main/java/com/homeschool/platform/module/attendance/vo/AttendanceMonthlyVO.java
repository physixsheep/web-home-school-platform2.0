package com.homeschool.platform.module.attendance.vo;

import java.math.BigDecimal;
import java.util.List;

public record AttendanceMonthlyVO(
        Long studentId,
        String studentName,
        String studentNo,
        String month,
        List<AttendanceDayVO> days,
        int normalCount,
        int lateCount,
        int earlyLeaveCount,
        int absentCount,
        int leaveCount,
        int recordedCount,
        BigDecimal attendanceRate) {
}
