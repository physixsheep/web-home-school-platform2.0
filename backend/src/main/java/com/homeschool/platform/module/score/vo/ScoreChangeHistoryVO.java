package com.homeschool.platform.module.score.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ScoreChangeHistoryVO {

    private Long id;
    private Long scoreId;
    private Long studentId;
    private String studentName;
    private String studentNo;
    private Integer revisionNo;
    private BigDecimal oldScore;
    private BigDecimal newScore;
    private Integer oldIsAbsent;
    private Integer newIsAbsent;
    private String oldRemark;
    private String newRemark;
    private String changedBy;
    private String changeReason;
    private LocalDateTime changedAt;
}
