package com.homeschool.platform.module.user.vo;

public record PermissionVO(
        Long id,
        Long parentId,
        String permissionCode,
        String permissionName,
        String permissionType,
        String routePath,
        int sortOrder,
        String status) {
}
