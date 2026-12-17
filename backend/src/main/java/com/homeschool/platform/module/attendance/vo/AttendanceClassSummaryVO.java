package com.homeschool.platform.module.attendance.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class AttendanceClassSummaryVO {

    private Long studentId;
    private String studentName;
    private String studentNo;
    private Long normalCount;
    private Long lateCount;
    private Long earlyLeaveCount;
    private Long absentCount;
    private Long leaveCount;
    private Long recordedCount;
    private BigDecimal attendanceRate;
}
