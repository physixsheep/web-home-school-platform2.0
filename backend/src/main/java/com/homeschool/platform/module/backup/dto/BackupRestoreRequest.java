package com.homeschool.platform.module.backup.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BackupRestoreRequest(
        @NotBlank(message = "请输入恢复确认文字")
        String confirmationText,

        @Size(max = 500, message = "恢复说明不能超过 500 个字符")
        String note) {
}
