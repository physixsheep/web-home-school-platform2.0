package com.homeschool.platform.module.attendance.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.homeschool.platform.common.constant.RoleCodes;
import com.homeschool.platform.common.exception.BusinessException;
import com.homeschool.platform.module.attendance.dto.AttendanceBatchRequest;
import com.homeschool.platform.module.attendance.dto.AttendanceRecordRequest;
import com.homeschool.platform.module.attendance.entity.Attendance;
import com.homeschool.platform.module.attendance.entity.AttendanceAlertLog;
import com.homeschool.platform.module.attendance.mapper.AttendanceAlertLogMapper;
import com.homeschool.platform.module.attendance.mapper.AttendanceMapper;
import com.homeschool.platform.module.attendance.mapper.AttendanceQueryMapper;
import com.homeschool.platform.module.attendance.vo.AttendanceClassOptionVO;
import com.homeschool.platform.module.attendance.vo.AttendanceClassSummaryVO;
import com.homeschool.platform.module.attendance.vo.AttendanceDayVO;
import com.homeschool.platform.module.attendance.vo.AttendanceEntryRowVO;
import com.homeschool.platform.module.attendance.vo.AttendanceMonthlyVO;
import com.homeschool.platform.module.leave.entity.LeaveRequest;
import com.homeschool.platform.module.leave.mapper.LeaveRequestMapper;
import com.homeschool.platform.module.leave.service.LeaveAccessService;
import com.homeschool.platform.module.notification.service.UserNotificationService;
import com.homeschool.platform.module.organization.entity.Grade;
import com.homeschool.platform.module.organization.entity.Parent;
import com.homeschool.platform.module.organization.entity.ParentStudent;
import com.homeschool.platform.module.organization.entity.SchoolClass;
import com.homeschool.platform.module.organization.entity.Student;
import com.homeschool.platform.module.organization.entity.StudentClass;
import com.homeschool.platform.module.organization.mapper.GradeMapper;
import com.homeschool.platform.module.organization.mapper.ParentMapper;
import com.homeschool.platform.module.organization.mapper.ParentStudentMapper;
import com.homeschool.platform.module.organization.mapper.SchoolClassMapper;
import com.homeschool.platform.module.organization.mapper.StudentClassMapper;
import com.homeschool.platform.module.organization.mapper.StudentMapper;
import com.homeschool.platform.module.user.entity.SysUser;
import com.homeschool.platform.module.user.mapper.SysUserMapper;
import com.homeschool.platform.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class AttendanceService {

    private static final Set<String> STATUSES = Set.of(
            "NORMAL", "LATE", "EARLY_LEAVE", "ABSENT", "LEAVE");
    private static final DateTimeFormatter MONTH_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM");

    private final AttendanceMapper attendanceMapper;
    private final AttendanceQueryMapper queryMapper;
    private final AttendanceAlertLogMapper alertLogMapper;
    private final LeaveRequestMapper leaveMapper;
    private final LeaveAccessService leaveAccessService;
    private final StudentClassMapper studentClassMapper;
    private final StudentMapper studentMapper;
    private final ParentStudentMapper parentStudentMapper;
    private final ParentMapper parentMapper;
    private final SysUserMapper userMapper;
    private final GradeMapper gradeMapper;
    private final SchoolClassMapper schoolClassMapper;
    private final UserNotificationService notificationService;
    private final int lateThreshold;
    private final int earlyLeaveThreshold;
    private final int absentThreshold;

    public AttendanceService(
            AttendanceMapper attendanceMapper,
            AttendanceQueryMapper queryMapper,
            AttendanceAlertLogMapper alertLogMapper,
            LeaveRequestMapper leaveMapper,
            LeaveAccessService leaveAccessService,
            StudentClassMapper studentClassMapper,
            StudentMapper studentMapper,
            ParentStudentMapper parentStudentMapper,
            ParentMapper parentMapper,
            SysUserMapper userMapper,
            GradeMapper gradeMapper,
            SchoolClassMapper schoolClassMapper,
            UserNotificationService notificationService,
            @Value("${app.attendance.late-threshold:3}") int lateThreshold,
            @Value("${app.attendance.early-leave-threshold:2}") int earlyLeaveThreshold,
            @Value("${app.attendance.absent-threshold:1}") int absentThreshold) {
        this.attendanceMapper = attendanceMapper;
        this.queryMapper = queryMapper;
        this.alertLogMapper = alertLogMapper;
        this.leaveMapper = leaveMapper;
        this.leaveAccessService = leaveAccessService;
        this.studentClassMapper = studentClassMapper;
        this.studentMapper = studentMapper;
        this.parentStudentMapper = parentStudentMapper;
        this.parentMapper = parentMapper;
        this.userMapper = userMapper;
        this.gradeMapper = gradeMapper;
        this.schoolClassMapper = schoolClassMapper;
        this.notificationService = notificationService;
        this.lateThreshold = Math.max(1, lateThreshold);
        this.earlyLeaveThreshold = Math.max(1, earlyLeaveThreshold);
        this.absentThreshold = Math.max(1, absentThreshold);
    }

    public List<AttendanceClassOptionVO> classOptions(UserPrincipal principal) {
        List<SchoolClass> classes;
        if (principal.getRoles().contains(RoleCodes.ADMIN)) {
            classes = schoolClassMapper.selectList(
                    Wrappers.<SchoolClass>lambdaQuery()
                            .eq(SchoolClass::getStatus, "ENABLED")
                            .orderByAsc(SchoolClass::getGradeId)
                            .orderByAsc(SchoolClass::getClassName));
        } else {
            List<Long> classIds = leaveAccessService.homeroomClassIds(principal);
            if (classIds.isEmpty()) {
                return List.of();
            }
            classes = schoolClassMapper.selectList(
                    Wrappers.<SchoolClass>lambdaQuery()
                            .in(SchoolClass::getId, classIds)
                            .eq(SchoolClass::getStatus, "ENABLED")
                            .orderByAsc(SchoolClass::getGradeId)
                            .orderByAsc(SchoolClass::getClassName));
        }
        if (classes.isEmpty()) {
            return List.of();
        }
        Set<Long> gradeIds = new HashSet<>();
        classes.forEach(item -> gradeIds.add(item.getGradeId()));
        Map<Long, Grade> grades = new HashMap<>();
        gradeMapper.selectBatchIds(gradeIds).forEach(grade -> grades.put(grade.getId(), grade));
        return classes.stream()
                .map(item -> {
                    Grade grade = grades.get(item.getGradeId());
                    String gradeName = grade == null ? "" : grade.getGradeName();
                    return new AttendanceClassOptionVO(
                            item.getId(),
                            gradeName + item.getClassName(),
                            item.getGradeId(),
                            gradeName,
                            item.getId(),
                            item.getClassName());
                })
                .toList();
    }

    public List<AttendanceEntryRowVO> entryRows(
            Long classId,
            LocalDate attendanceDate,
            UserPrincipal principal) {
        validateManageClass(classId, principal);
        return queryMapper.selectEntryRows(classId, attendanceDate);
    }

    @Transactional
    public int batchSave(
            AttendanceBatchRequest request,
            UserPrincipal principal) {
        LocalDate today = LocalDate.now();
        if (!today.equals(request.attendanceDate())) {
            throw new BusinessException(409, "仅可登记或修改当天考勤，历史考勤已锁定");
        }
        validateManageClass(request.classId(), principal);
        Set<Long> roster = new HashSet<>();
        studentClassMapper.selectList(
                        Wrappers.<StudentClass>lambdaQuery()
                                .eq(StudentClass::getClassId, request.classId())
                                .eq(StudentClass::getStatus, "CURRENT"))
                .forEach(item -> roster.add(item.getStudentId()));
        Set<Long> seen = new HashSet<>();
        int notifiedParents = 0;
        for (AttendanceRecordRequest record : request.records()) {
            if (!seen.add(record.studentId())) {
                throw new BusinessException("同一学生不能重复登记考勤");
            }
            if (!roster.contains(record.studentId())) {
                throw new BusinessException("考勤学生不属于当前班级");
            }
            if (!STATUSES.contains(record.status())) {
                throw new BusinessException("考勤状态不正确");
            }
            boolean approvedLeave = hasApprovedLeave(
                    record.studentId(),
                    request.attendanceDate());
            if (approvedLeave && !"LEAVE".equals(record.status())) {
                throw new BusinessException(
                        409,
                        "该学生当天有已批准请假，考勤应登记为“请假”");
            }
            attendanceMapper.upsert(
                    record.studentId(),
                    request.classId(),
                    request.attendanceDate(),
                    record.status(),
                    StringUtils.hasText(record.remark()) ? record.remark().trim() : null,
                    principal.getUserId(),
                    null);
            if (Set.of("LATE", "EARLY_LEAVE", "ABSENT").contains(record.status())) {
                notifiedParents += processThresholdAlerts(
                        record.studentId(),
                        request.attendanceDate());
            }
        }
        return notifiedParents;
    }

    @Transactional
    public void syncApprovedLeave(
            LeaveRequest leave,
            Long operatorUserId) {
        LocalDate date = leave.getStartAt().toLocalDate();
        LocalDate endDate = leave.getEndAt().toLocalDate();
        while (!date.isAfter(endDate)) {
            attendanceMapper.upsert(
                    leave.getStudentId(),
                    leave.getClassId(),
                    date,
                    "LEAVE",
                    "请假审批通过，请假类型：" + leaveTypeLabel(leave.getLeaveType()),
                    operatorUserId,
                    leave.getId());
            date = date.plusDays(1);
        }
    }

    public AttendanceMonthlyVO monthly(
            Long studentId,
            String month,
            UserPrincipal principal) {
        Long targetStudentId = resolveReadStudentId(principal, studentId);
        YearMonth yearMonth = parseMonth(month);
        Student student = studentMapper.selectById(targetStudentId);
        if (student == null) {
            throw new BusinessException(404, "学生不存在");
        }
        SysUser user = userMapper.selectById(student.getUserId());
        LocalDate from = yearMonth.atDay(1);
        LocalDate to = yearMonth.atEndOfMonth();
        List<AttendanceDayVO> days =
                queryMapper.selectMonthDays(targetStudentId, from, to);
        int normal = count(days, "NORMAL");
        int late = count(days, "LATE");
        int early = count(days, "EARLY_LEAVE");
        int absent = count(days, "ABSENT");
        int leave = count(days, "LEAVE");
        int recorded = days.size();
        BigDecimal rate = attendanceRate(
                normal + late + early,
                Math.max(0, recorded - leave));
        return new AttendanceMonthlyVO(
                student.getId(),
                user == null ? student.getStudentNo() : user.getRealName(),
                student.getStudentNo(),
                yearMonth.format(MONTH_FORMAT),
                days,
                normal,
                late,
                early,
                absent,
                leave,
                recorded,
                rate);
    }

    public List<AttendanceClassSummaryVO> classSummary(
            Long classId,
            LocalDate fromDate,
            LocalDate toDate,
            UserPrincipal principal) {
        validateManageClass(classId, principal);
        LocalDate from = fromDate == null
                ? LocalDate.now().withDayOfMonth(1)
                : fromDate;
        LocalDate to = toDate == null ? LocalDate.now() : toDate;
        if (from.isAfter(to)) {
            throw new BusinessException("统计开始日期不能晚于结束日期");
        }
        if (ChronoUnit.DAYS.between(from, to) > 370) {
            throw new BusinessException("考勤统计时间范围不能超过 370 天");
        }
        List<AttendanceClassSummaryVO> rows =
                queryMapper.selectClassSummary(classId, from, to);
        for (AttendanceClassSummaryVO row : rows) {
            long normal = value(row.getNormalCount());
            long late = value(row.getLateCount());
            long early = value(row.getEarlyLeaveCount());
            long absent = value(row.getAbsentCount());
            long leave = value(row.getLeaveCount());
            long recorded = value(row.getRecordedCount());
            row.setNormalCount(normal);
            row.setLateCount(late);
            row.setEarlyLeaveCount(early);
            row.setAbsentCount(absent);
            row.setLeaveCount(leave);
            row.setRecordedCount(recorded);
            row.setAttendanceRate(attendanceRate(
                    normal + late + early,
                    Math.max(0, recorded - leave)));
        }
        return rows;
    }

    private int processThresholdAlerts(Long studentId, LocalDate date) {
        YearMonth month = YearMonth.from(date);
        String monthText = month.format(MONTH_FORMAT);
        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth();
        int missed = 0;
        missed += sendThresholdAlert(
                studentId,
                monthText,
                from,
                to,
                "LATE",
                lateThreshold,
                "迟到");
        missed += sendThresholdAlert(
                studentId,
                monthText,
                from,
                to,
                "EARLY_LEAVE",
                earlyLeaveThreshold,
                "早退");
        missed += sendThresholdAlert(
                studentId,
                monthText,
                from,
                to,
                "ABSENT",
                absentThreshold,
                "缺勤");
        return missed;
    }

    private int sendThresholdAlert(
            Long studentId,
            String monthText,
            LocalDate from,
            LocalDate to,
            String status,
            int threshold,
            String label) {
        long count = attendanceMapper.selectCount(
                Wrappers.<Attendance>lambdaQuery()
                        .eq(Attendance::getStudentId, studentId)
                        .eq(Attendance::getStatus, status)
                        .between(Attendance::getAttendanceDate, from, to));
        if (count < threshold) {
            return 0;
        }
        if (alertLogMapper.selectCount(
                Wrappers.<AttendanceAlertLog>lambdaQuery()
                        .eq(AttendanceAlertLog::getStudentId, studentId)
                        .eq(AttendanceAlertLog::getAttendanceMonth, monthText)
                        .eq(AttendanceAlertLog::getAlertType, status)) > 0) {
            return 0;
        }
        List<Long> parentUserIds = parentUserIds(studentId);
        if (parentUserIds.isEmpty()) {
            return 0;
        }
        Student student = studentMapper.selectById(studentId);
        SysUser user = student == null ? null : userMapper.selectById(student.getUserId());
        String name = user == null ? "学生" : user.getRealName();
        notificationService.createForUsers(
                parentUserIds,
                null,
                "ATTENDANCE_ALERT",
                "考勤异常提醒",
                name + "在 " + monthText + " 已" + label + " " + count
                        + " 次，达到异常提醒阈值（" + threshold + " 次）。");
        AttendanceAlertLog log = new AttendanceAlertLog();
        log.setStudentId(studentId);
        log.setAttendanceMonth(monthText);
        log.setAlertType(status);
        log.setThresholdValue(threshold);
        log.setActualCount(Math.toIntExact(count));
        log.setNotifiedAt(LocalDateTime.now());
        alertLogMapper.insert(log);
        return parentUserIds.size();
    }

    private List<Long> parentUserIds(Long studentId) {
        List<Long> parentIds = parentStudentMapper.selectList(
                        Wrappers.<ParentStudent>lambdaQuery()
                                .eq(ParentStudent::getStudentId, studentId)
                                .eq(ParentStudent::getStatus, "ACTIVE"))
                .stream()
                .map(ParentStudent::getParentId)
                .distinct()
                .toList();
        if (parentIds.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = new LinkedHashSet<>();
        parentMapper.selectBatchIds(parentIds).stream()
                .filter(parent -> "ACTIVE".equals(parent.getStatus()))
                .map(Parent::getUserId)
                .filter(Objects::nonNull)
                .forEach(userIds::add);
        return new ArrayList<>(userIds);
    }

    private boolean hasApprovedLeave(Long studentId, LocalDate date) {
        LocalDateTime dayStart = date.atStartOfDay();
        LocalDateTime dayEnd = date.plusDays(1).atStartOfDay();
        return leaveMapper.selectCount(
                Wrappers.<LeaveRequest>lambdaQuery()
                        .eq(LeaveRequest::getStudentId, studentId)
                        .eq(LeaveRequest::getStatus, "APPROVED")
                        .lt(LeaveRequest::getStartAt, dayEnd)
                        .gt(LeaveRequest::getEndAt, dayStart)) > 0;
    }

    private void validateManageClass(Long classId, UserPrincipal principal) {
        SchoolClass schoolClass = schoolClassMapper.selectById(classId);
        if (schoolClass == null) {
            throw new BusinessException(404, "班级不存在");
        }
        if (principal.getRoles().contains(RoleCodes.ADMIN)) {
            return;
        }
        if (!leaveAccessService.homeroomClassIds(principal).contains(classId)) {
            throw new BusinessException(403, "只有当前班主任或管理员可以操作班级考勤");
        }
    }

    private Long resolveReadStudentId(
            UserPrincipal principal,
            Long requestedStudentId) {
        if (principal.getRoles().contains(RoleCodes.STUDENT)) {
            return leaveAccessService.requireStudent(principal).getId();
        }
        if (principal.getRoles().contains(RoleCodes.PARENT)) {
            if (requestedStudentId == null) {
                throw new BusinessException("家长查看考勤时必须选择孩子");
            }
            Parent parent = parentMapper.selectOne(
                    Wrappers.<Parent>lambdaQuery()
                            .eq(Parent::getUserId, principal.getUserId()));
            if (parent == null || parentStudentMapper.selectCount(
                    Wrappers.<ParentStudent>lambdaQuery()
                            .eq(ParentStudent::getParentId, parent.getId())
                            .eq(ParentStudent::getStudentId, requestedStudentId)
                            .eq(ParentStudent::getStatus, "ACTIVE")) == 0) {
                throw new BusinessException(403, "只能查看本人绑定孩子的考勤");
            }
            return requestedStudentId;
        }
        if (principal.getRoles().contains(RoleCodes.ADMIN)) {
            if (requestedStudentId == null) {
                throw new BusinessException("管理员查看个人考勤时必须选择学生");
            }
            return requestedStudentId;
        }
        throw new BusinessException(403, "当前角色不能查看个人考勤");
    }

    private YearMonth parseMonth(String value) {
        if (!StringUtils.hasText(value)) {
            return YearMonth.now();
        }
        try {
            return YearMonth.parse(value, MONTH_FORMAT);
        } catch (DateTimeParseException exception) {
            throw new BusinessException("月份格式应为 yyyy-MM");
        }
    }

    private int count(List<AttendanceDayVO> days, String status) {
        return (int) days.stream()
                .filter(day -> status.equals(day.getStatus()))
                .count();
    }

    private BigDecimal attendanceRate(long present, long denominator) {
        if (denominator <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(present)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP);
    }

    private long value(Long value) {
        return value == null ? 0L : value;
    }

    private String leaveTypeLabel(String leaveType) {
        return switch (leaveType) {
            case "SICK" -> "病假";
            case "PERSONAL" -> "事假";
            default -> "其他";
        };
    }
}
