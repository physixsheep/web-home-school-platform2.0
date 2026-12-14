package com.homeschool.platform.module.organization.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.homeschool.platform.module.organization.entity.Student;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface StudentMapper extends BaseMapper<Student> {

    @Select("""
            SELECT *
            FROM student
            WHERE id = #{studentId} AND deleted = 0
            FOR UPDATE
            """)
    Student selectByIdForUpdate(@Param("studentId") Long studentId);

    @Update("""
            UPDATE student
            SET gender = #{gender},
                birth_date = #{birthDate},
                enrollment_date = #{enrollmentDate}
            WHERE user_id = #{userId} AND deleted = 0
            """)
    int updatePersonalProfile(
            @Param("userId") Long userId,
            @Param("gender") String gender,
            @Param("birthDate") java.time.LocalDate birthDate,
            @Param("enrollmentDate") java.time.LocalDate enrollmentDate);
}

