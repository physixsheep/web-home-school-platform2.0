package com.homeschool.platform.module.attendance.vo;

import lombok.Data;

import java.time.LocalDate;

@Data
public class AttendanceDayVO {

    private LocalDate date;
    private String status;
    private String remark;
}
