package com.homeschool.platform.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(
        String issuer,
        long expirationMinutes,
        long refreshExpirationDays,
        String secret) {
}

