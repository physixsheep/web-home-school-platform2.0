package com.homeschool.platform.module.backup.vo;

import java.time.LocalDateTime;

public record BackupRecordVO(
        Long id,
        String backupName,
        String fileName,
        String backupType,
        String triggerType,
        String status,
        Long baseBackupId,
        Integer tableCount,
        Integer includedTableCount,
        Long totalRows,
        Long fileSize,
        String checksumSha256,
        String note,
        String errorMessage,
        Long createdBy,
        LocalDateTime createdAt,
        LocalDateTime completedAt) {
}
