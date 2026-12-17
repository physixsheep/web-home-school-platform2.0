package com.homeschool.platform.module.user.vo;

import java.util.List;

public record UserImportResultVO(
        int totalRows,
        int successCount,
        int failureCount,
        List<ImportErrorVO> errors) {
}
