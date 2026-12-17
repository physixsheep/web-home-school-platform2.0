package com.homeschool.platform.module.auth.controller;

import com.homeschool.platform.common.api.ApiResponse;
import com.homeschool.platform.module.auth.dto.ChangePasswordRequest;
import com.homeschool.platform.module.auth.dto.LoginRequest;
import com.homeschool.platform.module.auth.dto.LogoutRequest;
import com.homeschool.platform.module.auth.dto.RefreshTokenRequest;
import com.homeschool.platform.module.auth.dto.RegisterRequest;
import com.homeschool.platform.module.auth.service.AuthService;
import com.homeschool.platform.module.user.service.UserAdminService;
import com.homeschool.platform.module.auth.vo.CurrentUserResponse;
import com.homeschool.platform.module.auth.vo.LoginResponse;
import com.homeschool.platform.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "身份认证")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final UserAdminService userAdminService;

    public AuthController(
            AuthService authService,
            UserAdminService userAdminService) {
        this.authService = authService;
        this.userAdminService = userAdminService;
    }

    @Operation(summary = "学生或家长自助注册")
    @PostMapping("/register")
    public ApiResponse<java.util.Map<String, Long>> register(
            @Valid @RequestBody RegisterRequest request) {
        return ApiResponse.success(
                java.util.Map.of("id", userAdminService.register(request)));
    }

    @Operation(summary = "账号登录")
    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.success(authService.login(request));
    }

    @Operation(summary = "刷新访问令牌并轮换刷新令牌")
    @PostMapping("/refresh")
    public ApiResponse<LoginResponse> refresh(
            @Valid @RequestBody RefreshTokenRequest request) {
        return ApiResponse.success(authService.refresh(request));
    }

    @Operation(summary = "退出登录并使当前账号已签发 Token 失效")
    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody(required = false) LogoutRequest request) {
        authService.logout(principal, request);
        return ApiResponse.success();
    }

    @Operation(summary = "查询当前登录用户")
    @GetMapping("/me")
    public ApiResponse<CurrentUserResponse> currentUser(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(authService.currentUser(principal));
    }

    @Operation(summary = "修改当前账号密码并使历史 Token 失效")
    @PutMapping("/password")
    public ApiResponse<Void> changePassword(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(principal, request);
        return ApiResponse.success();
    }
}

