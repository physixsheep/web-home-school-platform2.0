package com.homeschool.platform.module.attendance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("attendance_alert_log")
public class AttendanceAlertLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long studentId;
    private String attendanceMonth;
    private String alertType;
    private Integer thresholdValue;
    private Integer actualCount;
    private LocalDateTime notifiedAt;
}
