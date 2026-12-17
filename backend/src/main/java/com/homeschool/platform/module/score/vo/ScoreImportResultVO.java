package com.homeschool.platform.module.score.vo;

import com.homeschool.platform.module.user.vo.ImportErrorVO;

import java.util.List;

public record ScoreImportResultVO(
        boolean imported,
        int totalRows,
        int successCount,
        int failureCount,
        List<ImportErrorVO> errors,
        String message) {
}
