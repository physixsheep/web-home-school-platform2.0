package com.homeschool.platform.module.statistics.mapper;

import com.homeschool.platform.module.statistics.vo.ChartItemVO;
import com.homeschool.platform.module.statistics.vo.ClassStatisticsVO;
import com.homeschool.platform.module.statistics.vo.GradeStatisticsVO;
import com.homeschool.platform.module.statistics.vo.StatisticsOverviewVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface StatisticsMapper {

    @Select("""
            SELECT
              (SELECT COUNT(*) FROM grade
               WHERE deleted = 0 AND status = 'ENABLED') AS grade_count,
              (SELECT COUNT(*) FROM school_class c
               JOIN grade g ON g.id = c.grade_id AND g.deleted = 0
               WHERE c.deleted = 0 AND c.status = 'ENABLED'
                 AND g.status = 'ENABLED') AS class_count,
              (SELECT COUNT(*) FROM student
               WHERE deleted = 0 AND status = 'ACTIVE') AS student_count,
              (SELECT COUNT(*) FROM teacher
               WHERE deleted = 0 AND status = 'ACTIVE') AS teacher_count,
              (SELECT COUNT(*) FROM parent
               WHERE deleted = 0 AND status = 'ACTIVE') AS parent_count,
              CAST(
                (SELECT COUNT(*) FROM student
                 WHERE deleted = 0 AND status = 'ACTIVE')
                / NULLIF(
                    (SELECT COUNT(*) FROM school_class c
                     JOIN grade g ON g.id = c.grade_id AND g.deleted = 0
                     WHERE c.deleted = 0 AND c.status = 'ENABLED'
                       AND g.status = 'ENABLED'),
                    0
                  )
                AS DECIMAL(10, 1)
              ) AS average_class_size,
              CAST(
                (SELECT COUNT(*) FROM student
                 WHERE deleted = 0 AND status = 'ACTIVE')
                / NULLIF(
                    (SELECT COUNT(*) FROM teacher
                     WHERE deleted = 0 AND status = 'ACTIVE'),
                    0
                  )
                AS DECIMAL(10, 1)
              ) AS student_teacher_ratio
            """)
    StatisticsOverviewVO selectSummary();

    @Select("""
            SELECT g.id AS grade_id,
                   g.grade_name,
                   COUNT(DISTINCT c.id) AS class_count,
                   COUNT(DISTINCT sc.student_id) AS student_count,
                   COUNT(DISTINCT tc.teacher_id) AS teacher_count,
                   COUNT(DISTINCT ps.parent_id) AS parent_count,
                   CAST(
                     COUNT(DISTINCT sc.student_id)
                     / NULLIF(COUNT(DISTINCT c.id), 0)
                     AS DECIMAL(10, 1)
                   ) AS average_class_size
            FROM grade g
            LEFT JOIN school_class c
              ON c.grade_id = g.id
             AND c.deleted = 0
             AND c.status = 'ENABLED'
            LEFT JOIN student_class sc
              ON sc.class_id = c.id
             AND sc.status = 'CURRENT'
             AND sc.deleted = 0
            LEFT JOIN parent_student ps
              ON ps.student_id = sc.student_id
             AND ps.status = 'ACTIVE'
            LEFT JOIN teacher_class tc
              ON tc.class_id = c.id
             AND tc.status = 'ACTIVE'
             AND tc.deleted = 0
            WHERE g.deleted = 0 AND g.status = 'ENABLED'
            GROUP BY g.id, g.grade_name, g.sort_order
            ORDER BY g.sort_order, g.id
            """)
    List<GradeStatisticsVO> selectGradeStatistics();

    @Select("""
            SELECT c.id AS class_id,
                   g.grade_name,
                   c.class_name,
                   COUNT(DISTINCT sc.student_id) AS student_count,
                   COUNT(DISTINCT tc.teacher_id) AS teacher_count,
                   COUNT(DISTINCT ps.parent_id) AS parent_count
            FROM school_class c
            JOIN grade g ON g.id = c.grade_id AND g.deleted = 0
            LEFT JOIN student_class sc
              ON sc.class_id = c.id
             AND sc.status = 'CURRENT'
             AND sc.deleted = 0
            LEFT JOIN parent_student ps
              ON ps.student_id = sc.student_id
             AND ps.status = 'ACTIVE'
            LEFT JOIN teacher_class tc
              ON tc.class_id = c.id
             AND tc.status = 'ACTIVE'
             AND tc.deleted = 0
            WHERE c.deleted = 0
              AND c.status = 'ENABLED'
              AND g.status = 'ENABLED'
            GROUP BY c.id, g.grade_name, g.sort_order, c.class_name
            ORDER BY g.sort_order, c.id
            """)
    List<ClassStatisticsVO> selectClassStatistics();

    @Select("""
            SELECT CASE s.gender
                     WHEN 'MALE' THEN '男生'
                     WHEN 'FEMALE' THEN '女生'
                     ELSE '未填写'
                   END AS name,
                   COUNT(*) AS value
            FROM student s
            WHERE s.deleted = 0 AND s.status = 'ACTIVE'
            GROUP BY s.gender
            ORDER BY value DESC
            """)
    List<ChartItemVO> selectStudentGenderDistribution();
}
