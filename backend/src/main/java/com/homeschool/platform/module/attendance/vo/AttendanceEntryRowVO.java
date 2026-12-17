package com.homeschool.platform.module.attendance.vo;

import lombok.Data;

@Data
public class AttendanceEntryRowVO {

    private Long studentId;
    private String studentName;
    private String studentNo;
    private String status;
    private String remark;
    private Boolean recorded;
}
