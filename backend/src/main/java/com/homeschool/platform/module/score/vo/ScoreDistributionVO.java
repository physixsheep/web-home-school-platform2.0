package com.homeschool.platform.module.score.vo;

import java.math.BigDecimal;

public record ScoreDistributionVO(
        String range,
        Long count,
        BigDecimal percentage) {
}
