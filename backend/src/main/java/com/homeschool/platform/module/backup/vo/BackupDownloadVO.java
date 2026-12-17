package com.homeschool.platform.module.backup.vo;

import org.springframework.core.io.Resource;

public record BackupDownloadVO(
        String fileName,
        long fileSize,
        Resource resource) {
}
