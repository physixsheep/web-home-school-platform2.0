package com.homeschool.platform.module.backup.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record BackupCreateRequest(
        @Pattern(
                regexp = "FULL|INCREMENTAL",
                message = "备份类型只能是 FULL 或 INCREMENTAL")
        String backupType,

        @Size(max = 500, message = "备份说明不能超过 500 个字符")
        String note) {
}
