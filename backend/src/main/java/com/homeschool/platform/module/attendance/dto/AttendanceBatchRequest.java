package com.homeschool.platform.module.attendance.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

public record AttendanceBatchRequest(
        @NotNull(message = "班级不能为空")
        Long classId,

        @NotNull(message = "考勤日期不能为空")
        LocalDate attendanceDate,

        @NotEmpty(message = "至少登记一名学生")
        List<@Valid AttendanceRecordRequest> records) {
}
