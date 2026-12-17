package com.homeschool.platform.module.profile.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record ProfileUpdateRequest(
        @NotBlank(message = "姓名不能为空")
        @Size(max = 50, message = "姓名不能超过 50 个字符")
        String realName,

        @Size(max = 20, message = "手机号不能超过 20 个字符")
        @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
        String phone,

        @Email(message = "邮箱格式不正确")
        @Size(max = 100, message = "邮箱不能超过 100 个字符")
        String email,

        @Size(max = 10, message = "性别值不正确")
        String gender,

        @Size(max = 50, message = "职称不能超过 50 个字符")
        String title,

        @Size(max = 100, message = "专业方向不能超过 100 个字符")
        String specialty,

        @Size(max = 20, message = "办公电话不能超过 20 个字符")
        String officePhone,

        LocalDate birthDate,
        LocalDate enrollmentDate,

        @Size(max = 100, message = "职业不能超过 100 个字符")
        String occupation,

        @Size(max = 20, message = "紧急联系电话不能超过 20 个字符")
        String emergencyContact) {
}
