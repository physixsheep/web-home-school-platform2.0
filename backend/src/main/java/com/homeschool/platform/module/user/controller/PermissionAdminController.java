package com.homeschool.platform.module.user.controller;

import com.homeschool.platform.common.api.ApiResponse;
import com.homeschool.platform.module.user.dto.RolePermissionUpdateRequest;
import com.homeschool.platform.module.user.service.PermissionAdminService;
import com.homeschool.platform.module.user.vo.PermissionVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "管理员-角色权限")
@RestController
@RequestMapping("/api/v1/admin")
public class PermissionAdminController {

    private final PermissionAdminService permissionService;

    public PermissionAdminController(PermissionAdminService permissionService) {
        this.permissionService = permissionService;
    }

    @Operation(summary = "查询全部权限点")
    @GetMapping("/permissions")
    @PreAuthorize("hasAuthority('role:read')")
    public ApiResponse<List<PermissionVO>> permissions() {
        return ApiResponse.success(permissionService.permissions());
    }

    @Operation(summary = "查询角色已分配权限")
    @GetMapping("/roles/{roleId}/permissions")
    @PreAuthorize("hasAuthority('role:read')")
    public ApiResponse<List<Long>> rolePermissions(@PathVariable Long roleId) {
        return ApiResponse.success(permissionService.rolePermissionIds(roleId));
    }

    @Operation(summary = "覆盖更新角色权限")
    @PutMapping("/roles/{roleId}/permissions")
    @PreAuthorize("hasAuthority('role:permission:update')")
    public ApiResponse<Void> updateRolePermissions(
            @PathVariable Long roleId,
            @Valid @RequestBody RolePermissionUpdateRequest request) {
        permissionService.updateRolePermissions(roleId, request.permissionIds());
        return ApiResponse.success();
    }
}
