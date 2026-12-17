package com.homeschool.platform.module.score.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.homeschool.platform.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("score_release")
public class ScoreRelease extends BaseEntity {

    private Long examId;
    private Long classId;
    private Long subjectId;
    private String status;
    private Long publishedBy;
    private LocalDateTime publishedAt;
    private Long withdrawnBy;
    private LocalDateTime withdrawnAt;
}
