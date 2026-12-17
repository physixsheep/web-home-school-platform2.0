package com.homeschool.platform.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

public class UserPrincipal implements UserDetails {

    private final Long userId;
    private final String username;
    private final String password;
    private final String realName;
    private final String status;
    private final int tokenVersion;
    private final boolean mustChangePassword;
    private final List<String> roles;
    private final List<String> permissions;
    private final LocalDateTime lockedUntil;

    public UserPrincipal(
            Long userId,
            String username,
            String password,
            String realName,
            String status,
            int tokenVersion,
            List<String> roles) {
        this(userId, username, password, realName, status, tokenVersion,
                roles, List.of(), null);
    }

    public UserPrincipal(
            Long userId,
            String username,
            String password,
            String realName,
            String status,
            int tokenVersion,
            List<String> roles,
            List<String> permissions,
            LocalDateTime lockedUntil) {
        this(userId, username, password, realName, status, tokenVersion,
                false, roles, permissions, lockedUntil);
    }

    public UserPrincipal(
            Long userId,
            String username,
            String password,
            String realName,
            String status,
            int tokenVersion,
            boolean mustChangePassword,
            List<String> roles,
            List<String> permissions,
            LocalDateTime lockedUntil) {
        this.userId = userId;
        this.username = username;
        this.password = password;
        this.realName = realName;
        this.status = status;
        this.tokenVersion = tokenVersion;
        this.mustChangePassword = mustChangePassword;
        this.roles = List.copyOf(roles);
        this.permissions = permissions == null ? List.of() : List.copyOf(permissions);
        this.lockedUntil = lockedUntil;
    }

    public Long getUserId() {
        return userId;
    }

    public String getRealName() {
        return realName;
    }

    public int getTokenVersion() {
        return tokenVersion;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    public List<String> getRoles() {
        return roles;
    }

    public List<String> getPermissions() {
        return permissions;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return Stream.concat(
                        roles.stream().map(role -> "ROLE_" + role),
                        permissions.stream())
                .distinct()
                .map(SimpleGrantedAuthority::new)
                .toList();
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return lockedUntil == null || !lockedUntil.isAfter(LocalDateTime.now());
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return "ENABLED".equals(status);
    }
}

