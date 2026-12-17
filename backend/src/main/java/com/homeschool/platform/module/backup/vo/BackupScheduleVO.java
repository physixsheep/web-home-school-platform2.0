package com.homeschool.platform.module.backup.vo;

public record BackupScheduleVO(
        boolean enabled,
        String dailyIncrementalCron,
        String weeklyFullCron,
        String storageRoot,
        int enabledBusinessTables) {
}
