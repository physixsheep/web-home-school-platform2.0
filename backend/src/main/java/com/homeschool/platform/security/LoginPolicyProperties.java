package com.homeschool.platform.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.login-policy")
public record LoginPolicyProperties(
        int maxFailures,
        int lockMinutes) {
}
