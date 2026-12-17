package com.homeschool.platform.module.user.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.homeschool.platform.common.exception.BusinessException;
import com.homeschool.platform.module.user.dto.RoleSaveRequest;
import com.homeschool.platform.module.user.entity.SysRole;
import com.homeschool.platform.module.user.entity.SysRolePermission;
import com.homeschool.platform.module.user.entity.SysUserRole;
import com.homeschool.platform.module.user.mapper.SysRoleMapper;
import com.homeschool.platform.module.user.mapper.SysRolePermissionMapper;
import com.homeschool.platform.module.user.mapper.SysUserRoleMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
public class RoleAdminService {

    private static final List<String> BUILT_IN_ROLES = List.of(
            "ADMIN", "TEACHER", "STUDENT", "PARENT");

    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRolePermissionMapper rolePermissionMapper;

    public RoleAdminService(
            SysRoleMapper roleMapper,
            SysUserRoleMapper userRoleMapper,
            SysRolePermissionMapper rolePermissionMapper) {
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.rolePermissionMapper = rolePermissionMapper;
    }

    @Transactional
    public Long create(RoleSaveRequest request) {
        String roleCode = request.roleCode().trim().toUpperCase();
        if (roleMapper.selectCount(
                Wrappers.<SysRole>lambdaQuery()
                        .eq(SysRole::getRoleCode, roleCode)) > 0) {
            throw new BusinessException(409, "角色编码已存在");
        }
        if (roleMapper.selectCount(
                Wrappers.<SysRole>lambdaQuery()
                        .eq(SysRole::getRoleName, request.roleName().trim())) > 0) {
            throw new BusinessException(409, "角色名称已存在");
        }
        SysRole role = new SysRole();
        role.setRoleCode(roleCode);
        role.setBaseRoleCode(request.baseRoleCode());
        role.setRoleName(request.roleName().trim());
        role.setDescription(trimToNull(request.description()));
        role.setStatus(request.status());
        roleMapper.insert(role);
        return role.getId();
    }

    @Transactional
    public void update(Long roleId, RoleSaveRequest request) {
        SysRole role = requireRole(roleId);
        if (BUILT_IN_ROLES.contains(role.getRoleCode())
                && !role.getRoleCode().equals(request.baseRoleCode())) {
            throw new BusinessException("内置角色不能修改基础业务角色");
        }
        String roleName = request.roleName().trim();
        long duplicateName = roleMapper.selectCount(
                Wrappers.<SysRole>lambdaQuery()
                        .eq(SysRole::getRoleName, roleName)
                        .ne(SysRole::getId, roleId));
        if (duplicateName > 0) {
            throw new BusinessException(409, "角色名称已存在");
        }
        role.setRoleName(roleName);
        role.setDescription(trimToNull(request.description()));
        role.setBaseRoleCode(request.baseRoleCode());
        role.setStatus(request.status());
        roleMapper.updateById(role);
    }

    @Transactional
    public void delete(Long roleId) {
        SysRole role = requireRole(roleId);
        if (BUILT_IN_ROLES.contains(role.getRoleCode())) {
            throw new BusinessException("内置角色不能删除");
        }
        if (userRoleMapper.selectCount(
                Wrappers.<SysUserRole>lambdaQuery()
                        .eq(SysUserRole::getRoleId, roleId)) > 0) {
            throw new BusinessException(409, "角色仍被用户使用，不能删除");
        }
        rolePermissionMapper.delete(
                Wrappers.<SysRolePermission>lambdaQuery()
                        .eq(SysRolePermission::getRoleId, roleId));
        roleMapper.deleteById(roleId);
    }

    private SysRole requireRole(Long roleId) {
        SysRole role = roleMapper.selectById(roleId);
        if (role == null) {
            throw new BusinessException(404, "角色不存在");
        }
        return role;
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
