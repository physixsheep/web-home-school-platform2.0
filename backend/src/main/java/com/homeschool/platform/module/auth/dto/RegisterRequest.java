package com.homeschool.platform.module.auth.dto;

import com.homeschool.platform.common.validation.PasswordPolicy;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record RegisterRequest(
        @NotBlank(message = "登录账号不能为空")
        @Size(max = 50, message = "登录账号不能超过 50 个字符")
        String username,

        @NotBlank(message = "密码不能为空")
        @Size(min = 8, max = 72, message = "密码长度必须为 8 到 72 个字符")
        @Pattern(regexp = PasswordPolicy.REGEX, message = PasswordPolicy.DESCRIPTION)
        String password,

        @NotBlank(message = "确认密码不能为空")
        String confirmPassword,

        @NotBlank(message = "姓名不能为空")
        @Size(max = 50, message = "姓名不能超过 50 个字符")
        String realName,

        @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
        String phone,

        @Email(message = "邮箱格式不正确")
        @Size(max = 100, message = "邮箱不能超过 100 个字符")
        String email,

        @NotBlank(message = "注册角色不能为空")
        @Pattern(regexp = "STUDENT|PARENT", message = "仅支持学生或家长自助注册")
        String roleCode,

        @Size(max = 30, message = "学号不能超过 30 个字符")
        String identifier,

        @Size(max = 10, message = "性别字段过长")
        String gender,

        LocalDate birthDate,
        LocalDate enrollmentDate) {
}
