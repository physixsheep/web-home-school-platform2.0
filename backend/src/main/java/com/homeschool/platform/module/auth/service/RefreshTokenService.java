package com.homeschool.platform.module.auth.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.homeschool.platform.common.exception.BusinessException;
import com.homeschool.platform.module.auth.entity.AuthRefreshToken;
import com.homeschool.platform.module.auth.mapper.AuthRefreshTokenMapper;
import com.homeschool.platform.security.JwtProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class RefreshTokenService {

    private final AuthRefreshTokenMapper refreshTokenMapper;
    private final JwtProperties jwtProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshTokenService(
            AuthRefreshTokenMapper refreshTokenMapper,
            JwtProperties jwtProperties) {
        this.refreshTokenMapper = refreshTokenMapper;
        this.jwtProperties = jwtProperties;
    }

    @Transactional
    public IssuedRefreshToken issue(Long userId, int tokenVersion) {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);
        LocalDateTime expiresAt = LocalDateTime.now()
                .plusDays(jwtProperties.refreshExpirationDays());

        AuthRefreshToken token = new AuthRefreshToken();
        token.setUserId(userId);
        token.setTokenHash(hash(rawToken));
        token.setTokenVersion(tokenVersion);
        token.setExpiresAt(expiresAt);
        refreshTokenMapper.insert(token);
        return new IssuedRefreshToken(rawToken, expiresAt);
    }

    public AuthRefreshToken requireActive(String rawToken) {
        if (!StringUtils.hasText(rawToken)) {
            throw new BusinessException(401, "刷新令牌不能为空");
        }
        AuthRefreshToken token = refreshTokenMapper.selectOne(
                Wrappers.<AuthRefreshToken>lambdaQuery()
                        .eq(AuthRefreshToken::getTokenHash, hash(rawToken))
                        .last("LIMIT 1"));
        if (token == null
                || token.getRevokedAt() != null
                || !token.getExpiresAt().isAfter(LocalDateTime.now())) {
            throw new BusinessException(401, "刷新令牌无效或已过期");
        }
        return token;
    }

    @Transactional
    public void consume(AuthRefreshToken token) {
        if (refreshTokenMapper.consumeIfActive(token.getId()) != 1) {
            throw new BusinessException(401, "刷新令牌已失效，请重新登录");
        }
    }

    @Transactional
    public void revokeAll(Long userId) {
        refreshTokenMapper.revokeAllByUserId(userId);
    }

    public long getExpirationSeconds() {
        return jwtProperties.refreshExpirationDays() * 24 * 60 * 60;
    }

    private String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    public record IssuedRefreshToken(String token, LocalDateTime expiresAt) {
    }
}
