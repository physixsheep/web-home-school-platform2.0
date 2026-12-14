package com.homeschool.platform.module.statistics.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class StatisticsOverviewVO {

    private Long gradeCount;
    private Long classCount;
    private Long studentCount;
    private Long teacherCount;
    private Long parentCount;
    private BigDecimal averageClassSize;
    private BigDecimal studentTeacherRatio;
    private List<GradeStatisticsVO> grades;
    private List<ClassStatisticsVO> classes;
    private List<ChartItemVO> genderDistribution;
}
