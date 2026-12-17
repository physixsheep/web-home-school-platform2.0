package com.homeschool.platform.module.user.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

public record RolePermissionUpdateRequest(
        @NotNull(message = "权限列表不能为空")
        List<Long> permissionIds) {
}
