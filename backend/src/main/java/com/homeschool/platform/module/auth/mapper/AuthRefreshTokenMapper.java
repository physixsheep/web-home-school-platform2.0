package com.homeschool.platform.module.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.homeschool.platform.module.auth.entity.AuthRefreshToken;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AuthRefreshTokenMapper extends BaseMapper<AuthRefreshToken> {

    @Update("""
            UPDATE auth_refresh_token
            SET revoked_at = CURRENT_TIMESTAMP(3)
            WHERE id = #{tokenId} AND revoked_at IS NULL
            """)
    int consumeIfActive(@Param("tokenId") Long tokenId);

    @Update("""
            UPDATE auth_refresh_token
            SET revoked_at = CURRENT_TIMESTAMP(3)
            WHERE user_id = #{userId} AND revoked_at IS NULL
            """)
    int revokeAllByUserId(@Param("userId") Long userId);
}
