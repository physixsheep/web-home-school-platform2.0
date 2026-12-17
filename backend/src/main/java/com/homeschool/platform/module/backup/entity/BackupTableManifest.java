package com.homeschool.platform.module.backup.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("backup_table_manifest")
public class BackupTableManifest {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long backupId;
    private String tableName;
    private Long rowCount;
    private String contentHash;
    private Integer included;
    private LocalDateTime createdAt;
}
