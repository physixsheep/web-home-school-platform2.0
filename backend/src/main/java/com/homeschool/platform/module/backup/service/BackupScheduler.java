package com.homeschool.platform.module.backup.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;

@Component
@ConditionalOnProperty(
        name = "app.backup.enabled",
        havingValue = "true",
        matchIfMissing = true)
public class BackupScheduler {

    private static final Logger log = LoggerFactory.getLogger(BackupScheduler.class);

    private final BackupService backupService;

    public BackupScheduler(BackupService backupService) {
        this.backupService = backupService;
    }

    @Scheduled(cron = "${app.backup.weekly-full-cron:0 15 3 * * SUN}")
    public void weeklyFullBackup() {
        run("FULL", "AUTO_WEEKLY_FULL");
    }

    @Scheduled(cron = "${app.backup.daily-incremental-cron:0 0 3 * * *}")
    public void dailyIncrementalBackup() {
        if (LocalDate.now().getDayOfWeek() == DayOfWeek.SUNDAY) {
            return;
        }
        run("INCREMENTAL", "AUTO_DAILY_INCREMENTAL");
    }

    private void run(String type, String trigger) {
        try {
            var result = backupService.createScheduled(type, trigger);
            log.info(
                    "Scheduled {} backup completed: id={}, tables={}, rows={}",
                    type,
                    result.id(),
                    result.includedTableCount(),
                    result.totalRows());
        } catch (RuntimeException exception) {
            log.error("Scheduled {} backup failed", type, exception);
        }
    }
}
