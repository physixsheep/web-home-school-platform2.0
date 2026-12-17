package com.homeschool.platform.module.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RoleSaveRequest(
        @NotBlank(message = "角色编码不能为空")
        @Pattern(
                regexp = "^[A-Z][A-Z0-9_]{1,29}$",
                message = "角色编码须以大写字母开头，只能包含大写字母、数字和下划线")
        String roleCode,

        @NotBlank(message = "角色名称不能为空")
        @Size(max = 50, message = "角色名称不能超过 50 个字符")
        String roleName,

        @Size(max = 255, message = "角色说明不能超过 255 个字符")
        String description,

        @NotBlank(message = "基础业务角色不能为空")
        @Pattern(
                regexp = "ADMIN|TEACHER|STUDENT|PARENT",
                message = "基础业务角色不正确")
        String baseRoleCode,

        @NotBlank(message = "角色状态不能为空")
        @Pattern(regexp = "ENABLED|DISABLED", message = "角色状态不正确")
        String status) {
}
