package com.homeschool.platform.module.statistics.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class GradeStatisticsVO {

    private Long gradeId;
    private String gradeName;
    private Long classCount;
    private Long studentCount;
    private Long teacherCount;
    private Long parentCount;
    private BigDecimal averageClassSize;
}
