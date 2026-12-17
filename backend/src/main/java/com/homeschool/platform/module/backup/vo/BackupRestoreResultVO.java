package com.homeschool.platform.module.backup.vo;

import java.util.List;

public record BackupRestoreResultVO(
        Long restoredBackupId,
        Long safetyBackupId,
        List<Long> appliedBackupIds,
        int restoredTableCount,
        long restoredRowCount,
        String message) {
}
