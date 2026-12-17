package com.homeschool.platform.module.auth.vo;

import java.util.List;

public record CurrentUserResponse(
        Long id,
        String username,
        String realName,
        List<String> roles,
        List<String> permissions,
        List<MenuVO> menus,
        boolean mustChangePassword) {
}

