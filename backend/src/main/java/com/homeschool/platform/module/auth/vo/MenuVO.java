package com.homeschool.platform.module.auth.vo;

public record MenuVO(
        String code,
        String label,
        String path,
        Long parentId,
        int sortOrder) {
}
