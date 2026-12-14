package com.homeschool.platform.module.organization.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.homeschool.platform.module.organization.entity.Parent;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ParentMapper extends BaseMapper<Parent> {

    @Update("""
            UPDATE parent
            SET gender = #{gender},
                occupation = #{occupation},
                emergency_contact = #{emergencyContact}
            WHERE user_id = #{userId} AND deleted = 0
            """)
    int updatePersonalProfile(
            @Param("userId") Long userId,
            @Param("gender") String gender,
            @Param("occupation") String occupation,
            @Param("emergencyContact") String emergencyContact);
}

