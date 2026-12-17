package com.homeschool.platform.module.assignment.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("assignment_reminder_log")
public class AssignmentReminderLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long assignmentId;
    private String reminderType;
    private LocalDateTime sentAt;
}
