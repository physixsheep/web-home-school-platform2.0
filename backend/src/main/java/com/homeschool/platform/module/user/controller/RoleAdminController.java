package com.homeschool.platform.module.user.controller;

import com.homeschool.platform.common.api.ApiResponse;
import com.homeschool.platform.module.user.dto.RoleSaveRequest;
import com.homeschool.platform.module.user.service.RoleAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "管理员-角色管理")
@RestController
@RequestMapping("/api/v1/admin/roles")
@PreAuthorize("hasAuthority('role:manage')")
public class RoleAdminController {

    private final RoleAdminService roleAdminService;

    public RoleAdminController(RoleAdminService roleAdminService) {
        this.roleAdminService = roleAdminService;
    }

    @Operation(summary = "创建自定义角色")
    @PostMapping
    public ApiResponse<Map<String, Long>> create(
            @Valid @RequestBody RoleSaveRequest request) {
        return ApiResponse.success(Map.of(
                "id", roleAdminService.create(request)));
    }

    @Operation(summary = "更新角色")
    @PutMapping("/{roleId}")
    public ApiResponse<Void> update(
            @PathVariable Long roleId,
            @Valid @RequestBody RoleSaveRequest request) {
        roleAdminService.update(roleId, request);
        return ApiResponse.success();
    }

    @Operation(summary = "删除未使用的自定义角色")
    @DeleteMapping("/{roleId}")
    public ApiResponse<Void> delete(@PathVariable Long roleId) {
        roleAdminService.delete(roleId);
        return ApiResponse.success();
    }
}
