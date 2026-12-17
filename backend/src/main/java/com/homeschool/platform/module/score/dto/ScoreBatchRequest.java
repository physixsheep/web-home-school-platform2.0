package com.homeschool.platform.module.score.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ScoreBatchRequest(
        @NotNull(message = "考试不能为空")
        Long examId,

        @NotNull(message = "班级不能为空")
        Long classId,

        @NotNull(message = "学科不能为空")
        Long subjectId,

        @Size(max = 255, message = "修改原因不能超过 255 个字符")
        String changeReason,

        @NotEmpty(message = "至少录入一条成绩")
        List<@Valid ScoreRecordRequest> records) {
}

