package com.homeschool.platform.module.score.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.homeschool.platform.common.constant.RoleCodes;
import com.homeschool.platform.common.exception.BusinessException;
import com.homeschool.platform.module.assignment.service.AssignmentAccessService;
import com.homeschool.platform.module.assignment.service.AssignmentOptionService;
import com.homeschool.platform.module.assignment.vo.TeachingOptionVO;
import com.homeschool.platform.module.organization.entity.Grade;
import com.homeschool.platform.module.organization.entity.Parent;
import com.homeschool.platform.module.organization.entity.ParentStudent;
import com.homeschool.platform.module.organization.entity.SchoolClass;
import com.homeschool.platform.module.organization.entity.Student;
import com.homeschool.platform.module.organization.entity.StudentClass;
import com.homeschool.platform.module.organization.entity.Subject;
import com.homeschool.platform.module.organization.mapper.GradeMapper;
import com.homeschool.platform.module.organization.mapper.ParentMapper;
import com.homeschool.platform.module.organization.mapper.ParentStudentMapper;
import com.homeschool.platform.module.organization.mapper.SchoolClassMapper;
import com.homeschool.platform.module.organization.mapper.StudentClassMapper;
import com.homeschool.platform.module.organization.mapper.StudentMapper;
import com.homeschool.platform.module.organization.mapper.SubjectMapper;
import com.homeschool.platform.module.score.dto.ScoreBatchRequest;
import com.homeschool.platform.module.score.dto.ScorePublishRequest;
import com.homeschool.platform.module.score.dto.ScoreRecordRequest;
import com.homeschool.platform.module.score.entity.Score;
import com.homeschool.platform.module.score.entity.ScoreChangeHistory;
import com.homeschool.platform.module.score.entity.ScoreRelease;
import com.homeschool.platform.module.score.entity.Examination;
import com.homeschool.platform.module.score.mapper.ExaminationMapper;
import com.homeschool.platform.module.score.mapper.ScoreChangeHistoryMapper;
import com.homeschool.platform.module.score.mapper.ScoreMapper;
import com.homeschool.platform.module.score.mapper.ScoreQueryMapper;
import com.homeschool.platform.module.score.mapper.ScoreReleaseMapper;
import com.homeschool.platform.module.score.vo.ExamOptionVO;
import com.homeschool.platform.module.score.vo.ScoreChangeHistoryVO;
import com.homeschool.platform.module.score.vo.ScoreDistributionVO;
import com.homeschool.platform.module.score.vo.ScoreEntryRowVO;
import com.homeschool.platform.module.score.vo.ScoreReportVO;
import com.homeschool.platform.module.score.vo.ScoreStatsVO;
import com.homeschool.platform.module.score.vo.ScoreWorkspaceOptionsVO;
import com.homeschool.platform.module.user.entity.SysUser;
import com.homeschool.platform.module.user.mapper.SysUserMapper;
import com.homeschool.platform.security.UserPrincipal;
import com.homeschool.platform.module.notification.service.UserNotificationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class ScoreService {

    private final ExaminationMapper examMapper;
    private final ScoreMapper scoreMapper;
    private final ScoreQueryMapper queryMapper;
    private final SubjectMapper subjectMapper;
    private final SchoolClassMapper schoolClassMapper;
    private final GradeMapper gradeMapper;
    private final StudentClassMapper studentClassMapper;
    private final StudentMapper studentMapper;
    private final SysUserMapper userMapper;
    private final AssignmentAccessService accessService;
    private final AssignmentOptionService optionService;
    private final ScoreReleaseMapper releaseMapper;
    private final ScoreChangeHistoryMapper historyMapper;
    private final ParentStudentMapper parentStudentMapper;
    private final ParentMapper parentMapper;
    private final UserNotificationService notificationService;

    public ScoreService(
            ExaminationMapper examMapper,
            ScoreMapper scoreMapper,
            ScoreQueryMapper queryMapper,
            SubjectMapper subjectMapper,
            SchoolClassMapper schoolClassMapper,
            GradeMapper gradeMapper,
            StudentClassMapper studentClassMapper,
            StudentMapper studentMapper,
            SysUserMapper userMapper,
            AssignmentAccessService accessService,
            AssignmentOptionService optionService,
            ScoreReleaseMapper releaseMapper,
            ScoreChangeHistoryMapper historyMapper,
            ParentStudentMapper parentStudentMapper,
            ParentMapper parentMapper,
            UserNotificationService notificationService) {
        this.examMapper = examMapper;
        this.scoreMapper = scoreMapper;
        this.queryMapper = queryMapper;
        this.subjectMapper = subjectMapper;
        this.schoolClassMapper = schoolClassMapper;
        this.gradeMapper = gradeMapper;
        this.studentClassMapper = studentClassMapper;
        this.studentMapper = studentMapper;
        this.userMapper = userMapper;
        this.accessService = accessService;
        this.optionService = optionService;
        this.releaseMapper = releaseMapper;
        this.historyMapper = historyMapper;
        this.parentStudentMapper = parentStudentMapper;
        this.parentMapper = parentMapper;
        this.notificationService = notificationService;
    }

    public ScoreWorkspaceOptionsVO workspaceOptions(UserPrincipal principal) {
        boolean admin = principal.getRoles().contains(RoleCodes.ADMIN);
        var assignmentOptions = optionService.options(principal);
        List<TeachingOptionVO> teachings = admin
                ? adminTeachingOptions()
                : assignmentOptions.teachings();
        if (admin) {
            return new ScoreWorkspaceOptionsVO(
                    queryMapper.selectPublishedExamOptions(), teachings);
        }
        Set<Long> classIds = new HashSet<>();
        Set<Long> gradeIds = new HashSet<>();
        teachings.forEach(item -> classIds.add(item.classId()));
        for (Long classId : classIds) {
            SchoolClass schoolClass = schoolClassMapper.selectById(classId);
            if (schoolClass != null) {
                gradeIds.add(schoolClass.getGradeId());
            }
        }
        List<ExamOptionVO> exams = queryMapper.selectPublishedExamOptions().stream()
                .filter(exam -> (exam.classId() != null && classIds.contains(exam.classId()))
                        || (exam.classId() == null && gradeIds.contains(exam.gradeId())))
                .toList();
        return new ScoreWorkspaceOptionsVO(exams, teachings);
    }

    private List<TeachingOptionVO> adminTeachingOptions() {
        List<Grade> grades = gradeMapper.selectList(
                Wrappers.<Grade>lambdaQuery()
                        .eq(Grade::getStatus, "ENABLED")
                        .orderByAsc(Grade::getSortOrder)
                        .orderByAsc(Grade::getId));
        List<Subject> subjects = subjectMapper.selectList(
                Wrappers.<Subject>lambdaQuery()
                        .eq(Subject::getStatus, "ENABLED")
                        .orderByAsc(Subject::getSortOrder)
                        .orderByAsc(Subject::getId));
        if (grades.isEmpty() || subjects.isEmpty()) {
            return List.of();
        }
        Map<Long, List<SchoolClass>> classesByGrade = new HashMap<>();
        schoolClassMapper.selectList(
                        Wrappers.<SchoolClass>lambdaQuery()
                                .eq(SchoolClass::getStatus, "ENABLED")
                                .orderByAsc(SchoolClass::getGradeId)
                                .orderByAsc(SchoolClass::getClassName)
                                .orderByAsc(SchoolClass::getId))
                .forEach(schoolClass -> classesByGrade
                        .computeIfAbsent(schoolClass.getGradeId(), key -> new ArrayList<>())
                        .add(schoolClass));
        List<TeachingOptionVO> result = new ArrayList<>();
        for (Grade grade : grades) {
            List<SchoolClass> classes = classesByGrade.get(grade.getId());
            if (classes == null) {
                continue;
            }
            for (SchoolClass schoolClass : classes) {
                for (Subject subject : subjects) {
                    result.add(new TeachingOptionVO(
                            schoolClass.getId(),
                            schoolClass.getClassName(),
                            grade.getId(),
                            grade.getGradeName(),
                            subject.getId(),
                            subject.getSubjectName(),
                            subject.getDefaultFullScore()));
                }
            }
        }
        return result;
    }

    public List<ScoreEntryRowVO> entryRows(
            Long examId,
            Long classId,
            Long subjectId,
            UserPrincipal principal) {
        validateEntryPermission(examId, classId, subjectId, principal);
        return queryMapper.selectEntryRows(examId, classId, subjectId);
    }

    @Transactional
    public void batchSave(ScoreBatchRequest request, UserPrincipal principal) {
        validateEntryPermission(
                request.examId(),
                request.classId(),
                request.subjectId(),
                principal);
        Subject subject = subjectMapper.selectById(request.subjectId());
        if (subject == null || !"ENABLED".equals(subject.getStatus())) {
            throw new BusinessException(404, "学科不存在或已停用");
        }
        boolean published = isPublished(
                request.examId(),
                request.classId(),
                request.subjectId());
        if (published
                && !principal.getRoles().contains(RoleCodes.ADMIN)) {
            throw new BusinessException(409, "成绩已发布，修改需由系统管理员操作");
        }
        Set<Long> currentStudentIds = new HashSet<>();
        studentClassMapper.selectList(
                        Wrappers.<StudentClass>lambdaQuery()
                                .eq(StudentClass::getClassId, request.classId())
                                .eq(StudentClass::getStatus, "CURRENT"))
                .forEach(item -> currentStudentIds.add(item.getStudentId()));

        Set<Long> requestStudentIds = new HashSet<>();
        String changeReason = StringUtils.hasText(request.changeReason())
                ? request.changeReason().trim()
                : published ? "管理员修改已发布成绩" : "成绩日常录入";
        for (ScoreRecordRequest record : request.records()) {
            if (!requestStudentIds.add(record.studentId())) {
                throw new BusinessException("同一学生不能重复提交多条成绩");
            }
            if (!currentStudentIds.contains(record.studentId())) {
                throw new BusinessException("成绩学生不属于当前班级");
            }
            boolean absent = Boolean.TRUE.equals(record.absent());
            if (absent && record.score() != null) {
                throw new BusinessException("缺考学生不能填写分数");
            }
            if (!absent && record.score() == null) {
                throw new BusinessException("未缺考学生必须填写分数");
            }
            if (!absent
                    && (record.score().compareTo(BigDecimal.ZERO) < 0
                    || record.score().compareTo(subject.getDefaultFullScore()) > 0)) {
                throw new BusinessException(
                        record.studentId() + " 的成绩超出 0 到 "
                                + subject.getDefaultFullScore() + " 的范围");
            }
            saveScoreChange(
                    request.examId(),
                    request.classId(),
                    request.subjectId(),
                    record.studentId(),
                    absent ? null : record.score(),
                    absent ? 1 : 0,
                    StringUtils.hasText(record.remark())
                            ? record.remark().trim()
                            : null,
                    principal.getUserId(),
                    changeReason);
        }
    }

    public ScoreStatsVO statistics(
            Long examId,
            Long classId,
            Long subjectId,
            UserPrincipal principal) {
        validateEntryPermission(examId, classId, subjectId, principal);
        ScoreStatsVO result = queryMapper.selectClassStatistics(examId, classId, subjectId);
        if (result == null) {
            result = new ScoreStatsVO();
        }
        Subject subject = subjectMapper.selectById(subjectId);
        long classStudentCount = studentClassMapper.selectCount(
                Wrappers.<StudentClass>lambdaQuery()
                        .eq(StudentClass::getClassId, classId)
                        .eq(StudentClass::getStatus, "CURRENT"));
        long enteredCount = valueOrZero(result.getEnteredCount());
        long absentCount = valueOrZero(result.getAbsentCount());
        long passCount = valueOrZero(result.getPassCount());
        long excellentCount = valueOrZero(result.getExcellentCount());
        long scoredCount = Math.max(0, enteredCount - absentCount);
        result.setClassStudentCount(classStudentCount);
        result.setEnteredCount(enteredCount);
        result.setAbsentCount(absentCount);
        result.setPassCount(passCount);
        result.setExcellentCount(excellentCount);
        result.setPassRate(calculateRate(passCount, scoredCount));
        result.setExcellentRate(calculateRate(excellentCount, scoredCount));
        ScoreRelease release = findRelease(examId, classId, subjectId);
        result.setReleaseStatus(release == null ? "UNPUBLISHED" : release.getStatus());
        result.setPublishedAt(release == null ? null : release.getPublishedAt());
        result.setDistribution(buildDistribution(
                queryMapper.selectClassScoreValues(examId, classId, subjectId),
                subject == null ? BigDecimal.valueOf(100) : subject.getDefaultFullScore()));
        return result;
    }

    @Transactional
    public int publishScores(
            ScorePublishRequest request,
            UserPrincipal principal) {
        validateEntryPermission(
                request.examId(),
                request.classId(),
                request.subjectId(),
                principal);
        long classStudentCount = studentClassMapper.selectCount(
                Wrappers.<StudentClass>lambdaQuery()
                        .eq(StudentClass::getClassId, request.classId())
                        .eq(StudentClass::getStatus, "CURRENT"));
        if (classStudentCount == 0) {
            throw new BusinessException(409, "当前班级没有学生，不能发布成绩");
        }
        long enteredCount = scoreMapper.selectCount(
                Wrappers.<Score>lambdaQuery()
                        .eq(Score::getExamId, request.examId())
                        .eq(Score::getClassId, request.classId())
                        .eq(Score::getSubjectId, request.subjectId()));
        if (enteredCount < classStudentCount) {
            throw new BusinessException(
                    409,
                    "仍有 " + (classStudentCount - enteredCount)
                            + " 名学生的成绩未录入，不能发布");
        }
        ScoreRelease release = findRelease(
                request.examId(),
                request.classId(),
                request.subjectId());
        if (release != null && "PUBLISHED".equals(release.getStatus())) {
            throw new BusinessException(409, "该班级学科成绩已经发布");
        }
        LocalDateTime now = LocalDateTime.now();
        if (release == null) {
            release = new ScoreRelease();
            release.setExamId(request.examId());
            release.setClassId(request.classId());
            release.setSubjectId(request.subjectId());
            release.setStatus("PUBLISHED");
            release.setPublishedBy(principal.getUserId());
            release.setPublishedAt(now);
            releaseMapper.insert(release);
        } else {
            release.setStatus("PUBLISHED");
            release.setPublishedBy(principal.getUserId());
            release.setPublishedAt(now);
            release.setWithdrawnBy(null);
            release.setWithdrawnAt(null);
            releaseMapper.updateById(release);
        }

        List<Long> recipientUserIds = releaseRecipients(request.classId());
        Examination exam = examMapper.selectById(request.examId());
        SchoolClass schoolClass = schoolClassMapper.selectById(request.classId());
        Subject subject = subjectMapper.selectById(request.subjectId());
        String title = "考试成绩已发布";
        String content = (exam == null ? "本次考试" : "《" + exam.getName() + "》")
                + "的"
                + (schoolClass == null ? "班级" : schoolClass.getClassName())
                + (subject == null ? "学科" : subject.getSubjectName())
                + "成绩已发布，请登录平台查看。";
        notificationService.createForUsers(
                recipientUserIds,
                null,
                "SCORE_RELEASE",
                title,
                content);
        return recipientUserIds.size();
    }

    @Transactional
    public void withdrawScores(
            ScorePublishRequest request,
            UserPrincipal principal) {
        if (!principal.getRoles().contains(RoleCodes.ADMIN)) {
            throw new BusinessException(403, "只有系统管理员可以撤回成绩发布");
        }
        validateEntryPermission(
                request.examId(),
                request.classId(),
                request.subjectId(),
                principal);
        ScoreRelease release = findRelease(
                request.examId(),
                request.classId(),
                request.subjectId());
        if (release == null || !"PUBLISHED".equals(release.getStatus())) {
            throw new BusinessException(409, "当前成绩尚未发布或已经撤回");
        }
        release.setStatus("WITHDRAWN");
        release.setWithdrawnBy(principal.getUserId());
        release.setWithdrawnAt(LocalDateTime.now());
        releaseMapper.updateById(release);
    }

    public List<ScoreChangeHistoryVO> history(
            Long examId,
            Long classId,
            Long subjectId,
            UserPrincipal principal) {
        validateEntryPermission(examId, classId, subjectId, principal);
        return queryMapper.selectChangeHistory(examId, classId, subjectId);
    }

    public ScoreReportVO report(Long studentId, UserPrincipal principal) {
        Long targetStudentId = accessService.resolveReadStudentId(principal, studentId);
        Student student = studentMapper.selectById(targetStudentId);
        if (student == null) {
            throw new BusinessException(404, "学生不存在");
        }
        SysUser user = userMapper.selectById(student.getUserId());
        return new ScoreReportVO(
                student.getId(),
                user == null ? student.getStudentNo() : user.getRealName(),
                student.getStudentNo(),
                queryMapper.selectStudentScoreItems(student.getId()),
                queryMapper.selectStudentTrends(student.getId()));
    }

    private void saveScoreChange(
            Long examId,
            Long classId,
            Long subjectId,
            Long studentId,
            BigDecimal newScore,
            int newIsAbsent,
            String newRemark,
            Long operatorId,
            String changeReason) {
        Score existing = scoreMapper.selectOne(
                Wrappers.<Score>lambdaQuery()
                        .eq(Score::getExamId, examId)
                        .eq(Score::getStudentId, studentId)
                        .eq(Score::getSubjectId, subjectId));
        String normalizedRemark = StringUtils.hasText(newRemark)
                ? newRemark.trim()
                : null;
        if (existing != null
                && Objects.equals(existing.getScore(), newScore)
                && Objects.equals(existing.getIsAbsent(), newIsAbsent)
                && Objects.equals(existing.getRemark(), normalizedRemark)) {
            return;
        }
        int nextRevision = existing == null || existing.getVersion() == null
                ? 1
                : existing.getVersion() + 1;
        scoreMapper.upsert(
                examId,
                studentId,
                subjectId,
                classId,
                newScore,
                newIsAbsent,
                normalizedRemark,
                operatorId);
        Score saved = scoreMapper.selectOne(
                Wrappers.<Score>lambdaQuery()
                        .eq(Score::getExamId, examId)
                        .eq(Score::getStudentId, studentId)
                        .eq(Score::getSubjectId, subjectId));
        if (saved == null) {
            throw new BusinessException("成绩保存后未能读取到记录");
        }
        ScoreChangeHistory history = new ScoreChangeHistory();
        history.setScoreId(saved.getId());
        history.setExamId(examId);
        history.setClassId(classId);
        history.setSubjectId(subjectId);
        history.setStudentId(studentId);
        history.setRevisionNo(nextRevision);
        history.setOldScore(existing == null ? null : existing.getScore());
        history.setNewScore(newScore);
        history.setOldIsAbsent(existing == null ? null : existing.getIsAbsent());
        history.setNewIsAbsent(newIsAbsent);
        history.setOldRemark(existing == null ? null : existing.getRemark());
        history.setNewRemark(normalizedRemark);
        history.setChangedBy(operatorId);
        history.setChangeReason(changeReason);
        history.setChangedAt(LocalDateTime.now());
        historyMapper.insert(history);
    }

    private boolean isPublished(Long examId, Long classId, Long subjectId) {
        ScoreRelease release = findRelease(examId, classId, subjectId);
        return release != null && "PUBLISHED".equals(release.getStatus());
    }

    private ScoreRelease findRelease(Long examId, Long classId, Long subjectId) {
        return releaseMapper.selectOne(
                Wrappers.<ScoreRelease>lambdaQuery()
                        .eq(ScoreRelease::getExamId, examId)
                        .eq(ScoreRelease::getClassId, classId)
                        .eq(ScoreRelease::getSubjectId, subjectId));
    }

    private List<Long> releaseRecipients(Long classId) {
        List<Long> studentIds = studentClassMapper.selectList(
                        Wrappers.<StudentClass>lambdaQuery()
                                .eq(StudentClass::getClassId, classId)
                                .eq(StudentClass::getStatus, "CURRENT"))
                .stream()
                .map(StudentClass::getStudentId)
                .distinct()
                .toList();
        if (studentIds.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = new LinkedHashSet<>();
        studentMapper.selectBatchIds(studentIds).stream()
                .filter(student -> "ACTIVE".equals(student.getStatus()))
                .map(Student::getUserId)
                .filter(Objects::nonNull)
                .forEach(userIds::add);
        List<Long> parentIds = parentStudentMapper.selectList(
                        Wrappers.<ParentStudent>lambdaQuery()
                                .in(ParentStudent::getStudentId, studentIds)
                                .eq(ParentStudent::getStatus, "ACTIVE"))
                .stream()
                .map(ParentStudent::getParentId)
                .distinct()
                .toList();
        if (!parentIds.isEmpty()) {
            parentMapper.selectBatchIds(parentIds).stream()
                    .filter(parent -> "ACTIVE".equals(parent.getStatus()))
                    .map(Parent::getUserId)
                    .filter(Objects::nonNull)
                    .forEach(userIds::add);
        }
        return new ArrayList<>(userIds);
    }

    private List<ScoreDistributionVO> buildDistribution(
            List<BigDecimal> values,
            BigDecimal fullScore) {
        int[] counts = new int[5];
        if (fullScore != null && fullScore.compareTo(BigDecimal.ZERO) > 0) {
            for (BigDecimal value : values) {
                BigDecimal ratio = value
                        .multiply(BigDecimal.valueOf(100))
                        .divide(fullScore, 6, RoundingMode.HALF_UP);
                if (ratio.compareTo(BigDecimal.valueOf(90)) >= 0) {
                    counts[4]++;
                } else if (ratio.compareTo(BigDecimal.valueOf(80)) >= 0) {
                    counts[3]++;
                } else if (ratio.compareTo(BigDecimal.valueOf(70)) >= 0) {
                    counts[2]++;
                } else if (ratio.compareTo(BigDecimal.valueOf(60)) >= 0) {
                    counts[1]++;
                } else {
                    counts[0]++;
                }
            }
        }
        long total = values.size();
        return List.of(
                distributionItem("90%及以上", counts[4], total),
                distributionItem("80%～89%", counts[3], total),
                distributionItem("70%～79%", counts[2], total),
                distributionItem("60%～69%", counts[1], total),
                distributionItem("60%以下", counts[0], total));
    }

    private ScoreDistributionVO distributionItem(
            String range,
            long count,
            long total) {
        return new ScoreDistributionVO(
                range,
                count,
                calculateRate(count, total));
    }

    private BigDecimal calculateRate(long count, long total) {
        if (total <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(count)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
    }

    private long valueOrZero(Long value) {
        return value == null ? 0L : value;
    }

    private void validateEntryPermission(
            Long examId,
            Long classId,
            Long subjectId,
            UserPrincipal principal) {
        Examination exam = examMapper.selectById(examId);
        if (exam == null || !"PUBLISHED".equals(exam.getStatus())) {
            throw new BusinessException(404, "考试不存在或未发布");
        }
        SchoolClass schoolClass = schoolClassMapper.selectById(classId);
        if (schoolClass == null || !schoolClass.getGradeId().equals(exam.getGradeId())) {
            throw new BusinessException("成绩班级与考试年级不匹配");
        }
        if (exam.getClassId() != null && !exam.getClassId().equals(classId)) {
            throw new BusinessException(403, "该考试不包含当前班级");
        }
        if (principal.getRoles().contains(RoleCodes.ADMIN)) {
            return;
        }
        var teacher = accessService.requireTeacher(principal);
        accessService.requireTeaching(teacher.getId(), classId, subjectId);
    }
}

