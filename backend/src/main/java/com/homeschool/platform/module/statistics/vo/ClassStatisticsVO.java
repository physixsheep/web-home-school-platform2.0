package com.homeschool.platform.module.statistics.vo;

import lombok.Data;

@Data
public class ClassStatisticsVO {

    private Long classId;
    private String gradeName;
    private String className;
    private Long studentCount;
    private Long teacherCount;
    private Long parentCount;
}
