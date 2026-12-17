package com.homeschool.platform.module.auth.service;

import com.homeschool.platform.common.exception.BusinessException;
import com.homeschool.platform.common.validation.PasswordPolicy;
import com.homeschool.platform.module.auth.dto.ChangePasswordRequest;
import com.homeschool.platform.module.auth.dto.LoginRequest;
import com.homeschool.platform.module.auth.dto.LogoutRequest;
import com.homeschool.platform.module.auth.dto.RefreshTokenRequest;
import com.homeschool.platform.module.auth.entity.AuthRefreshToken;
import com.homeschool.platform.module.auth.vo.CurrentUserResponse;
import com.homeschool.platform.module.auth.vo.LoginResponse;
import com.homeschool.platform.module.user.entity.SysUser;
import com.homeschool.platform.module.user.mapper.SysUserMapper;
import com.homeschool.platform.security.JwtService;
import com.homeschool.platform.security.LoginPolicyProperties;
import com.homeschool.platform.security.UserDetailsServiceImpl;
import com.homeschool.platform.security.UserPrincipal;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final UserDetailsServiceImpl userDetailsService;
    private final LoginPolicyProperties loginPolicy;

    public AuthService(
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            SysUserMapper userMapper,
            PasswordEncoder passwordEncoder,
            RefreshTokenService refreshTokenService,
            UserDetailsServiceImpl userDetailsService,
            LoginPolicyProperties loginPolicy) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenService = refreshTokenService;
        this.userDetailsService = userDetailsService;
        this.loginPolicy = loginPolicy;
    }

    public LoginResponse login(LoginRequest request) {
        String username = request.username().trim();
        SysUser existing = userMapper.selectOne(
                Wrappers.<SysUser>lambdaQuery()
                        .and(query -> query
                                .eq(SysUser::getUsername, username)
                                .or()
                                .eq(SysUser::getPhone, username))
                        .last("LIMIT 1"));
        LocalDateTime now = LocalDateTime.now();
        if (existing != null && existing.getLockedUntil() != null) {
            if (existing.getLockedUntil().isAfter(now)) {
                throw new BusinessException(423, "账号已锁定，请稍后重试");
            }
            userMapper.resetLoginFailures(existing.getId());
        }
        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            username,
                            request.password()));
            UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
            userMapper.resetLoginFailures(principal.getUserId());
            userMapper.touchLastLogin(principal.getUserId());
            return issueSession(principal);
        } catch (AuthenticationException exception) {
            if (existing != null && "ENABLED".equals(existing.getStatus())) {
                userMapper.recordLoginFailure(
                        existing.getId(),
                        loginPolicy.maxFailures(),
                        now.plusMinutes(loginPolicy.lockMinutes()));
                SysUser failed = userMapper.selectById(existing.getId());
                if (failed != null
                        && failed.getLockedUntil() != null
                        && failed.getLockedUntil().isAfter(now)) {
                    throw new BusinessException(
                            423,
                            "连续登录失败 " + loginPolicy.maxFailures()
                                    + " 次，账号已锁定 " + loginPolicy.lockMinutes()
                                    + " 分钟");
                }
            }
            throw new BusinessException(401, "账号或密码错误，或账号已被禁用");
        }
    }

    @Transactional
    public LoginResponse refresh(RefreshTokenRequest request) {
        AuthRefreshToken stored = refreshTokenService.requireActive(request.refreshToken());
        SysUser user = userMapper.selectById(stored.getUserId());
        LocalDateTime now = LocalDateTime.now();
        if (user == null
                || !"ENABLED".equals(user.getStatus())
                || !stored.getTokenVersion().equals(user.getTokenVersion())
                || (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now))) {
            refreshTokenService.consume(stored);
            throw new BusinessException(401, "刷新令牌无效或账号状态已变化");
        }
        UserPrincipal principal =
                (UserPrincipal) userDetailsService.loadUserByUsername(user.getUsername());
        refreshTokenService.consume(stored);
        userMapper.touchLastLogin(user.getId());
        return issueSession(principal);
    }

    @Transactional
    public void logout(UserPrincipal principal, LogoutRequest request) {
        if (principal == null) {
            throw new BusinessException(401, "登录状态无效");
        }
        userMapper.incrementTokenVersion(principal.getUserId());
        refreshTokenService.revokeAll(principal.getUserId());
        SecurityContextHolder.clearContext();
    }

    public CurrentUserResponse currentUser(UserPrincipal principal) {
        if (principal == null) {
            throw new BusinessException(401, "登录状态无效");
        }
        return toCurrentUser(principal);
    }

    @Transactional
    public void changePassword(
            UserPrincipal principal,
            ChangePasswordRequest request) {
        if (principal == null) {
            throw new BusinessException(401, "登录状态无效");
        }
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw new BusinessException(400, "两次输入的新密码不一致");
        }
        PasswordPolicy.validate(request.newPassword());

        SysUser user = userMapper.selectById(principal.getUserId());
        if (user == null || !"ENABLED".equals(user.getStatus())) {
            throw new BusinessException(401, "账号不存在或已停用");
        }
        if (!passwordEncoder.matches(
                request.currentPassword(),
                user.getPasswordHash())) {
            throw new BusinessException(400, "当前密码不正确");
        }
        if (passwordEncoder.matches(
                request.newPassword(),
                user.getPasswordHash())) {
            throw new BusinessException(400, "新密码不能与当前密码相同");
        }

        int updated = userMapper.updatePasswordAndInvalidateTokens(
                principal.getUserId(),
                passwordEncoder.encode(request.newPassword()));
        if (updated != 1) {
            throw new BusinessException(400, "密码修改失败，请稍后重试");
        }
        refreshTokenService.revokeAll(principal.getUserId());
        SecurityContextHolder.clearContext();
    }

    private LoginResponse issueSession(UserPrincipal principal) {
        String token = jwtService.generateToken(principal);
        RefreshTokenService.IssuedRefreshToken refreshToken =
                refreshTokenService.issue(
                        principal.getUserId(),
                        principal.getTokenVersion());
        return new LoginResponse(
                token,
                refreshToken.token(),
                "Bearer",
                jwtService.getExpirationSeconds(),
                refreshTokenService.getExpirationSeconds(),
                toCurrentUser(principal));
    }

    private CurrentUserResponse toCurrentUser(UserPrincipal principal) {
        return new CurrentUserResponse(
                principal.getUserId(),
                principal.getUsername(),
                principal.getRealName(),
                principal.getRoles(),
                principal.getPermissions(),
                userMapper.selectMenusByUserId(principal.getUserId()),
                principal.isMustChangePassword());
    }
}

