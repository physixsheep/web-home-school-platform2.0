package com.homeschool.platform.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RefreshTokenRequest(
        @NotBlank(message = "刷新令牌不能为空")
        @Size(max = 200, message = "刷新令牌格式不正确")
        String refreshToken) {
}
