package com.homeschool.platform.module.assignment.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record AssignmentBatchGradeRequest(
        @NotNull(message = "作业不能为空")
        Long assignmentId,

        @NotEmpty(message = "请至少选择一份作业")
        List<@Valid @NotNull AssignmentBatchGradeItem> records) {
}
