package com.homeschool.platform.module.user.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.homeschool.platform.common.exception.BusinessException;
import com.homeschool.platform.module.user.entity.SysPermission;
import com.homeschool.platform.module.user.entity.SysRole;
import com.homeschool.platform.module.user.entity.SysRolePermission;
import com.homeschool.platform.module.user.mapper.SysPermissionMapper;
import com.homeschool.platform.module.user.mapper.SysRoleMapper;
import com.homeschool.platform.module.user.mapper.SysRolePermissionMapper;
import com.homeschool.platform.module.user.vo.PermissionVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
public class PermissionAdminService {

    private final SysPermissionMapper permissionMapper;
    private final SysRolePermissionMapper rolePermissionMapper;
    private final SysRoleMapper roleMapper;

    public PermissionAdminService(
            SysPermissionMapper permissionMapper,
            SysRolePermissionMapper rolePermissionMapper,
            SysRoleMapper roleMapper) {
        this.permissionMapper = permissionMapper;
        this.rolePermissionMapper = rolePermissionMapper;
        this.roleMapper = roleMapper;
    }

    public List<PermissionVO> permissions() {
        return permissionMapper.selectList(
                        Wrappers.<SysPermission>lambdaQuery()
                                .orderByAsc(SysPermission::getPermissionType)
                                .orderByAsc(SysPermission::getSortOrder)
                                .orderByAsc(SysPermission::getId))
                .stream()
                .map(this::toVO)
                .toList();
    }

    public List<Long> rolePermissionIds(Long roleId) {
        requireRole(roleId);
        return rolePermissionMapper.selectList(
                        Wrappers.<SysRolePermission>lambdaQuery()
                                .eq(SysRolePermission::getRoleId, roleId)
                                .orderByAsc(SysRolePermission::getPermissionId))
                .stream()
                .map(SysRolePermission::getPermissionId)
                .toList();
    }

    @Transactional
    public void updateRolePermissions(Long roleId, List<Long> requestedIds) {
        SysRole role = requireRole(roleId);
        Set<Long> permissionIds = new LinkedHashSet<>();
        if (requestedIds != null) {
            requestedIds.stream()
                    .filter(Objects::nonNull)
                    .forEach(permissionIds::add);
        }
        if (!permissionIds.isEmpty()) {
            List<SysPermission> found = permissionMapper.selectBatchIds(permissionIds);
            if (found.size() != permissionIds.size()) {
                throw new BusinessException("存在无效的权限点");
            }
        }
        if ("ADMIN".equals(role.getRoleCode())) {
            SysPermission core = permissionMapper.selectOne(
                    Wrappers.<SysPermission>lambdaQuery()
                            .eq(SysPermission::getPermissionCode, "role:permission:update")
                            .last("LIMIT 1"));
            if (core == null || !permissionIds.contains(core.getId())) {
                throw new BusinessException("管理员角色必须保留角色权限配置权限");
            }
        }

        rolePermissionMapper.delete(
                Wrappers.<SysRolePermission>lambdaQuery()
                        .eq(SysRolePermission::getRoleId, roleId));
        for (Long permissionId : permissionIds) {
            SysRolePermission relation = new SysRolePermission();
            relation.setRoleId(roleId);
            relation.setPermissionId(permissionId);
            rolePermissionMapper.insert(relation);
        }
    }

    private SysRole requireRole(Long roleId) {
        SysRole role = roleMapper.selectById(roleId);
        if (role == null) {
            throw new BusinessException(404, "角色不存在");
        }
        return role;
    }

    private PermissionVO toVO(SysPermission permission) {
        return new PermissionVO(
                permission.getId(),
                permission.getParentId(),
                permission.getPermissionCode(),
                permission.getPermissionName(),
                permission.getPermissionType(),
                permission.getRoutePath(),
                permission.getSortOrder() == null ? 0 : permission.getSortOrder(),
                permission.getStatus());
    }
}
