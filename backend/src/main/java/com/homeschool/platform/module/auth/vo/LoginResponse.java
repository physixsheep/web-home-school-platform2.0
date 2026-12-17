package com.homeschool.platform.module.auth.vo;

public record LoginResponse(
        String token,
        String refreshToken,
        String tokenType,
        long expiresIn,
        long refreshExpiresIn,
        CurrentUserResponse user) {
}

