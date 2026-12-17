package com.homeschool.platform.module.score.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("score_change_history")
public class ScoreChangeHistory {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long scoreId;
    private Long examId;
    private Long classId;
    private Long subjectId;
    private Long studentId;
    private Integer revisionNo;
    private BigDecimal oldScore;
    private BigDecimal newScore;
    private Integer oldIsAbsent;
    private Integer newIsAbsent;
    private String oldRemark;
    private String newRemark;
    private Long changedBy;
    private String changeReason;
    private LocalDateTime changedAt;
}
