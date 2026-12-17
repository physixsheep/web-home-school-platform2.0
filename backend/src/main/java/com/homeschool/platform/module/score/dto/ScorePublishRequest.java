package com.homeschool.platform.module.score.dto;

import jakarta.validation.constraints.NotNull;

public record ScorePublishRequest(
        @NotNull(message = "考试不能为空")
        Long examId,

        @NotNull(message = "班级不能为空")
        Long classId,

        @NotNull(message = "学科不能为空")
        Long subjectId) {
}
