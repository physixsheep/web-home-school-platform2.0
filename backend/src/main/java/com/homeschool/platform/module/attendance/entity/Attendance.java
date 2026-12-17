package com.homeschool.platform.module.attendance.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.homeschool.platform.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("attendance")
public class Attendance extends BaseEntity {

    private Long studentId;
    private Long classId;
    private LocalDate attendanceDate;
    private String status;
    private String remark;
    private Long recordedBy;
    private Long leaveRequestId;
}
