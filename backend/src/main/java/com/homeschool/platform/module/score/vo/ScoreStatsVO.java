package com.homeschool.platform.module.score.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class ScoreStatsVO {

    private Long classStudentCount;
    private Long enteredCount;
    private Long absentCount;
    private Long passCount;
    private Long excellentCount;
    private BigDecimal averageScore;
    private BigDecimal highestScore;
    private BigDecimal lowestScore;
    private BigDecimal passRate;
    private BigDecimal excellentRate;
    private String releaseStatus;
    private LocalDateTime publishedAt;
    private List<ScoreDistributionVO> distribution;
}

