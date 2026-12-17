package com.homeschool.platform.module.profile.controller;

import com.homeschool.platform.common.api.ApiResponse;
import com.homeschool.platform.module.profile.dto.ProfileUpdateRequest;
import com.homeschool.platform.module.profile.service.ProfileService;
import com.homeschool.platform.module.profile.vo.MyProfileVO;
import com.homeschool.platform.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "当前用户资料")
@RestController
@RequestMapping("/api/v1/profile")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @Operation(summary = "查询当前账号和人员档案资料")
    @GetMapping("/me")
    @PreAuthorize("hasAuthority('profile:read')")
    public ApiResponse<MyProfileVO> currentProfile(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(profileService.currentProfile(principal));
    }

    @Operation(summary = "完善当前账号的个人信息，所有字段均为选填")
    @PutMapping("/me")
    @PreAuthorize("hasAuthority('profile:update')")
    public ApiResponse<MyProfileVO> updateProfile(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ProfileUpdateRequest request) {
        return ApiResponse.success(
                profileService.updateProfile(principal, request));
    }
}
