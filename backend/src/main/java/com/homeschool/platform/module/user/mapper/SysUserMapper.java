package com.homeschool.platform.module.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.homeschool.platform.module.auth.vo.MenuVO;
import com.homeschool.platform.module.user.entity.SysUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {

    @Select("""
            SELECT DISTINCT COALESCE(r.base_role_code, r.role_code)
            FROM sys_user_role ur
            JOIN sys_role r ON r.id = ur.role_id AND r.deleted = 0
            WHERE ur.user_id = #{userId} AND r.status = 'ENABLED'
            ORDER BY COALESCE(r.base_role_code, r.role_code)
            """)
    List<String> selectRoleCodesByUserId(@Param("userId") Long userId);

    @Select("""
            SELECT DISTINCT p.permission_code
            FROM sys_user_role ur
            JOIN sys_role r ON r.id = ur.role_id
                AND r.deleted = 0 AND r.status = 'ENABLED'
            JOIN sys_role_permission rp ON rp.role_id = r.id
            JOIN sys_permission p ON p.id = rp.permission_id
                AND p.deleted = 0 AND p.status = 'ENABLED'
            WHERE ur.user_id = #{userId}
              AND p.permission_type = 'ACTION'
            ORDER BY p.permission_code
            """)
    List<String> selectPermissionCodesByUserId(@Param("userId") Long userId);

    @Select("""
            SELECT DISTINCT
                   p.permission_code AS code,
                   p.permission_name AS label,
                   p.route_path AS path,
                   p.parent_id AS parentId,
                   p.sort_order AS sortOrder
            FROM sys_user_role ur
            JOIN sys_role r ON r.id = ur.role_id
                AND r.deleted = 0 AND r.status = 'ENABLED'
            JOIN sys_role_permission rp ON rp.role_id = r.id
            JOIN sys_permission p ON p.id = rp.permission_id
                AND p.deleted = 0 AND p.status = 'ENABLED'
            WHERE ur.user_id = #{userId}
              AND p.permission_type = 'MENU'
              AND p.route_path IS NOT NULL
            ORDER BY p.sort_order, p.permission_code
            """)
    List<MenuVO> selectMenusByUserId(@Param("userId") Long userId);

    @Update("""
            UPDATE sys_user
            SET last_login_at = CURRENT_TIMESTAMP(3)
            WHERE id = #{userId} AND deleted = 0
            """)
    int touchLastLogin(@Param("userId") Long userId);

    @Update("""
            UPDATE sys_user
            SET failed_login_count = 0,
                locked_until = NULL
            WHERE id = #{userId} AND deleted = 0
            """)
    int resetLoginFailures(@Param("userId") Long userId);

    @Update("""
            UPDATE sys_user
            SET locked_until = CASE
                    WHEN failed_login_count + 1 >= #{maxFailures}
                    THEN #{lockedUntil}
                    ELSE locked_until
                END,
                failed_login_count = failed_login_count + 1
            WHERE id = #{userId} AND deleted = 0
            """)
    int recordLoginFailure(
            @Param("userId") Long userId,
            @Param("maxFailures") int maxFailures,
            @Param("lockedUntil") LocalDateTime lockedUntil);

    @Update("""
            UPDATE sys_user
            SET token_version = token_version + 1
            WHERE id = #{userId} AND deleted = 0
            """)
    int incrementTokenVersion(@Param("userId") Long userId);

    @Update("""
            UPDATE sys_user
            SET password_hash = #{passwordHash},
                token_version = token_version + 1,
                must_change_pwd = 0
            WHERE id = #{userId} AND deleted = 0
            """)
    int updatePasswordAndInvalidateTokens(
            @Param("userId") Long userId,
            @Param("passwordHash") String passwordHash);

    @Update("""
            UPDATE sys_user
            SET real_name = #{realName},
                phone = #{phone},
                email = #{email}
            WHERE id = #{userId} AND deleted = 0
            """)
    int updateContactInfo(
            @Param("userId") Long userId,
            @Param("realName") String realName,
            @Param("phone") String phone,
            @Param("email") String email);
}

