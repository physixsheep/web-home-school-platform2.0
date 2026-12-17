package com.homeschool.platform.module.attendance.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AttendanceRecordRequest(
        @NotNull(message = "学生不能为空")
        Long studentId,

        @NotNull(message = "考勤状态不能为空")
        @Pattern(
                regexp = "NORMAL|LATE|EARLY_LEAVE|ABSENT|LEAVE",
                message = "考勤状态不正确")
        String status,

        @Size(max = 255, message = "备注不能超过 255 个字符")
        String remark) {
}
