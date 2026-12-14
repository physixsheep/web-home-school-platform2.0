package com.homeschool.platform.module.organization.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.homeschool.platform.module.organization.entity.Teacher;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface TeacherMapper extends BaseMapper<Teacher> {

    @Update("""
            UPDATE teacher
            SET gender = #{gender},
                title = #{title},
                specialty = #{specialty},
                office_phone = #{officePhone}
            WHERE user_id = #{userId} AND deleted = 0
            """)
    int updatePersonalProfile(
            @Param("userId") Long userId,
            @Param("gender") String gender,
            @Param("title") String title,
            @Param("specialty") String specialty,
            @Param("officePhone") String officePhone);
}

