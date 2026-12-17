package com.homeschool.platform.module.backup.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("backup_record")
public class BackupRecord {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String backupName;
    private String fileName;
    private String backupType;
    private String triggerType;
    private String status;
    private Long baseBackupId;
    private Integer tableCount;
    private Integer includedTableCount;
    private Long totalRows;
    private Long fileSize;
    private String checksumSha256;
    private String note;
    private String errorMessage;
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime completedAt;
}
