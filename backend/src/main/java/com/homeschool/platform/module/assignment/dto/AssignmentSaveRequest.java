package com.homeschool.platform.module.assignment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record AssignmentSaveRequest(
        @NotBlank(message = "作业标题不能为空")
        @Size(max = 200, message = "作业标题不能超过 200 个字符")
        String title,

        @NotBlank(message = "作业内容不能为空")
        @Size(max = 50000, message = "作业内容不能超过 50000 个字符")
        String content,

        @Pattern(
                regexp = "WRITTEN|ORAL|PRACTICAL",
                message = "作业类型不正确")
        String assignmentType,

        @NotNull(message = "作业班级不能为空")
        Long classId,

        @NotNull(message = "作业学科不能为空")
        Long subjectId,

        @NotNull(message = "截止时间不能为空")
        LocalDateTime deadline,

        @Min(value = 0, message = "迟交小时数不能小于 0")
        @Max(value = 168, message = "迟交小时数不能超过 168")
        Integer lateSubmitHours,

        @DecimalMin(value = "0.01", message = "作业满分必须大于 0")
        BigDecimal maxScore,

        List<Long> attachmentIds) {
}

