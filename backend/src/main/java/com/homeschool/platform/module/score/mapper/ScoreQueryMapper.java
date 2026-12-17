package com.homeschool.platform.module.score.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.homeschool.platform.module.score.dto.ExamQuery;
import com.homeschool.platform.module.score.vo.ExamOptionVO;
import com.homeschool.platform.module.score.vo.ExamVO;
import com.homeschool.platform.module.score.vo.ScoreChangeHistoryVO;
import com.homeschool.platform.module.score.vo.ScoreEntryRowVO;
import com.homeschool.platform.module.score.vo.ScoreItemVO;
import com.homeschool.platform.module.score.vo.ScoreStatsVO;
import com.homeschool.platform.module.score.vo.ScoreTrendVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.math.BigDecimal;

@Mapper
public interface ScoreQueryMapper {

    @Select("""
            <script>
            SELECT e.id,
                   e.name,
                   e.exam_type,
                   e.grade_id,
                   g.grade_name,
                   e.class_id,
                   c.class_name,
                   e.academic_year,
                   e.term,
                   e.exam_date,
                   e.status,
                   e.created_at
            FROM examination e
            JOIN grade g ON g.id = e.grade_id AND g.deleted = 0
            LEFT JOIN school_class c ON c.id = e.class_id AND c.deleted = 0
            WHERE e.deleted = 0
            <if test="query.status != null and query.status != ''">
                AND e.status = #{query.status}
            </if>
            <if test="query.academicYear != null and query.academicYear != ''">
                AND e.academic_year = #{query.academicYear}
            </if>
            <if test="query.keyword != null and query.keyword != ''">
                AND (e.name LIKE CONCAT('%', #{query.keyword}, '%')
                     OR e.exam_type LIKE CONCAT('%', #{query.keyword}, '%'))
            </if>
            ORDER BY e.exam_date DESC, e.id DESC
            </script>
            """)
    IPage<ExamVO> selectExamPage(
            Page<ExamVO> page,
            @Param("query") ExamQuery query);

    @Select("""
            SELECT e.id,
                   e.name,
                   e.exam_date,
                   e.grade_id,
                   e.class_id,
                   g.grade_name,
                   c.class_name
            FROM examination e
            JOIN grade g ON g.id = e.grade_id AND g.deleted = 0
            LEFT JOIN school_class c ON c.id = e.class_id AND c.deleted = 0
            WHERE e.deleted = 0 AND e.status = 'PUBLISHED'
            ORDER BY e.exam_date DESC, e.id DESC
            """)
    List<ExamOptionVO> selectPublishedExamOptions();

    @Select("""
            SELECT s.id AS student_id,
                   u.real_name AS student_name,
                   s.student_no,
                   sc.score,
                   COALESCE(sc.is_absent, 0) AS is_absent,
                   sc.remark,
                   CASE
                     WHEN sc.score IS NULL THEN NULL
                     ELSE RANK() OVER (
                       PARTITION BY sc.exam_id, sc.class_id, sc.subject_id
                       ORDER BY sc.score DESC
                     )
                   END AS class_rank
            FROM student_class stc
            JOIN student s ON s.id = stc.student_id AND s.deleted = 0
            JOIN sys_user u ON u.id = s.user_id AND u.deleted = 0
            LEFT JOIN score sc
                ON sc.exam_id = #{examId}
               AND sc.student_id = s.id
               AND sc.subject_id = #{subjectId}
               AND sc.deleted = 0
            WHERE stc.class_id = #{classId}
              AND stc.status = 'CURRENT'
              AND stc.deleted = 0
            ORDER BY s.student_no
            """)
    List<ScoreEntryRowVO> selectEntryRows(
            @Param("examId") Long examId,
            @Param("classId") Long classId,
            @Param("subjectId") Long subjectId);

    @Select("""
            SELECT e.id AS exam_id,
                   e.name AS exam_name,
                   e.exam_type,
                   e.exam_date,
                   e.academic_year,
                   e.term,
                   sc.class_id,
                   c.class_name,
                   sc.subject_id,
                   sub.subject_name,
                   sc.score,
                   sub.default_full_score AS full_score,
                   sc.is_absent,
                   sc.remark,
                   ranking.class_rank,
                   (
                     SELECT COUNT(*)
                     FROM score class_score
                     WHERE class_score.exam_id = sc.exam_id
                       AND class_score.class_id = sc.class_id
                       AND class_score.subject_id = sc.subject_id
                       AND class_score.deleted = 0
                       AND class_score.is_absent = 0
                   ) AS class_size
            FROM score sc
            JOIN examination e ON e.id = sc.exam_id AND e.deleted = 0
            JOIN school_class c ON c.id = sc.class_id AND c.deleted = 0
            JOIN subject sub ON sub.id = sc.subject_id AND sub.deleted = 0
            JOIN score_release score_release_info
              ON score_release_info.exam_id = sc.exam_id
             AND score_release_info.class_id = sc.class_id
             AND score_release_info.subject_id = sc.subject_id
             AND score_release_info.status = 'PUBLISHED'
             AND score_release_info.deleted = 0
            LEFT JOIN (
                SELECT id,
                       RANK() OVER (
                         PARTITION BY exam_id, class_id, subject_id
                         ORDER BY score DESC
                       ) AS class_rank
                FROM score
                WHERE deleted = 0 AND score IS NOT NULL
            ) ranking ON ranking.id = sc.id
            WHERE sc.student_id = #{studentId}
              AND sc.deleted = 0
              AND e.status = 'PUBLISHED'
            ORDER BY e.exam_date DESC, sub.sort_order, sc.id
            """)
    List<ScoreItemVO> selectStudentScoreItems(@Param("studentId") Long studentId);

    @Select("""
            SELECT e.id AS exam_id,
                   e.name AS exam_name,
                   e.exam_date,
                   e.academic_year,
                   e.term,
                   SUM(sc.score) AS total_score,
                   AVG(sc.score) AS average_score,
                   COUNT(sc.score) AS subject_count,
                   MAX(overall.total_rank) AS total_rank,
                   MAX(overall.class_size) AS class_size
            FROM score sc
            JOIN examination e ON e.id = sc.exam_id AND e.deleted = 0
            JOIN score_release score_release_info
              ON score_release_info.exam_id = sc.exam_id
             AND score_release_info.class_id = sc.class_id
             AND score_release_info.subject_id = sc.subject_id
             AND score_release_info.status = 'PUBLISHED'
             AND score_release_info.deleted = 0
            JOIN (
                SELECT ranked.exam_id,
                       ranked.class_id,
                       ranked.student_id,
                       ranked.total_rank,
                       COUNT(*) OVER (
                         PARTITION BY ranked.exam_id, ranked.class_id
                       ) AS class_size
                FROM (
                    SELECT totals.exam_id,
                           totals.class_id,
                           totals.student_id,
                           RANK() OVER (
                             PARTITION BY totals.exam_id, totals.class_id
                             ORDER BY SUM(totals.score) DESC
                           ) AS total_rank
                    FROM score totals
                    JOIN score_release totals_release
                      ON totals_release.exam_id = totals.exam_id
                     AND totals_release.class_id = totals.class_id
                     AND totals_release.subject_id = totals.subject_id
                     AND totals_release.status = 'PUBLISHED'
                     AND totals_release.deleted = 0
                    WHERE totals.deleted = 0
                      AND totals.score IS NOT NULL
                    GROUP BY totals.exam_id, totals.class_id, totals.student_id
                ) ranked
            ) overall
              ON overall.exam_id = sc.exam_id
             AND overall.class_id = sc.class_id
             AND overall.student_id = sc.student_id
            WHERE sc.student_id = #{studentId}
              AND sc.deleted = 0
              AND e.status = 'PUBLISHED'
            GROUP BY e.id, e.name, e.exam_date, e.academic_year, e.term
            ORDER BY e.exam_date, e.id
            """)
    List<ScoreTrendVO> selectStudentTrends(@Param("studentId") Long studentId);

    @Select("""
            SELECT COUNT(sc.id) AS entered_count,
                   COALESCE(SUM(CASE WHEN sc.is_absent = 1 THEN 1 ELSE 0 END), 0)
                       AS absent_count,
                   COALESCE(SUM(CASE
                     WHEN sc.is_absent = 0
                      AND sc.score >= sub.default_full_score * 0.60
                     THEN 1 ELSE 0
                   END), 0) AS pass_count,
                   COALESCE(SUM(CASE
                     WHEN sc.is_absent = 0
                      AND sc.score >= sub.default_full_score * 0.85
                     THEN 1 ELSE 0
                   END), 0) AS excellent_count,
                   AVG(CASE WHEN sc.is_absent = 0 THEN sc.score END)
                       AS average_score,
                   MAX(CASE WHEN sc.is_absent = 0 THEN sc.score END)
                       AS highest_score,
                   MIN(CASE WHEN sc.is_absent = 0 THEN sc.score END)
                       AS lowest_score
            FROM score sc
            JOIN subject sub ON sub.id = sc.subject_id AND sub.deleted = 0
            WHERE sc.exam_id = #{examId}
              AND sc.class_id = #{classId}
              AND sc.subject_id = #{subjectId}
              AND sc.deleted = 0
            """)
    ScoreStatsVO selectClassStatistics(
            @Param("examId") Long examId,
            @Param("classId") Long classId,
            @Param("subjectId") Long subjectId);

    @Select("""
            SELECT score
            FROM score
            WHERE exam_id = #{examId}
              AND class_id = #{classId}
              AND subject_id = #{subjectId}
              AND deleted = 0
              AND is_absent = 0
              AND score IS NOT NULL
            """)
    List<BigDecimal> selectClassScoreValues(
            @Param("examId") Long examId,
            @Param("classId") Long classId,
            @Param("subjectId") Long subjectId);

    @Select("""
            SELECT history.id,
                   history.score_id,
                   history.student_id,
                   student.student_no,
                   user.real_name AS student_name,
                   history.revision_no,
                   history.old_score,
                   history.new_score,
                   history.old_is_absent,
                   history.new_is_absent,
                   history.old_remark,
                   history.new_remark,
                   operator.real_name AS changed_by,
                   history.change_reason,
                   history.changed_at
            FROM score_change_history history
            JOIN score score_record ON score_record.id = history.score_id
            JOIN student student ON student.id = history.student_id
            JOIN sys_user user ON user.id = student.user_id
            JOIN sys_user operator ON operator.id = history.changed_by
            WHERE history.exam_id = #{examId}
              AND history.class_id = #{classId}
              AND history.subject_id = #{subjectId}
            ORDER BY history.changed_at DESC, history.id DESC
            LIMIT 200
            """)
    List<ScoreChangeHistoryVO> selectChangeHistory(
            @Param("examId") Long examId,
            @Param("classId") Long classId,
            @Param("subjectId") Long subjectId);
}

