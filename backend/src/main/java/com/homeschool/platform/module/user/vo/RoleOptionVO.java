package com.homeschool.platform.module.user.vo;

public record RoleOptionVO(
        Long id,
        String roleCode,
        String roleName,
        String description,
        String baseRoleCode,
        String status,
        boolean builtIn) {
}

