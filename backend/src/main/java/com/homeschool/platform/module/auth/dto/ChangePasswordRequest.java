package com.homeschool.platform.module.auth.dto;

import com.homeschool.platform.common.validation.PasswordPolicy;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @NotBlank(message = "当前密码不能为空")
        @Size(max = 72, message = "当前密码长度不能超过 72 个字符")
        String currentPassword,

        @NotBlank(message = "新密码不能为空")
        @Size(min = 8, max = 72, message = "新密码长度必须为 8 到 72 个字符")
        @Pattern(regexp = PasswordPolicy.REGEX, message = PasswordPolicy.DESCRIPTION)
        String newPassword,

        @NotBlank(message = "确认密码不能为空")
        @Size(max = 72, message = "确认密码长度不能超过 72 个字符")
        String confirmPassword) {
}
