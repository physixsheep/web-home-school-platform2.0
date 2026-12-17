package com.homeschool.platform.module.attendance.service;

import com.homeschool.platform.common.constant.RoleCodes;
import com.homeschool.platform.common.exception.BusinessException;
import com.homeschool.platform.module.attendance.dto.AttendanceBatchRequest;
import com.homeschool.platform.module.attendance.dto.AttendanceRecordRequest;
import com.homeschool.platform.module.attendance.entity.AttendanceAlertLog;
import com.homeschool.platform.module.attendance.mapper.AttendanceAlertLogMapper;
import com.homeschool.platform.module.attendance.mapper.AttendanceMapper;
import com.homeschool.platform.module.attendance.mapper.AttendanceQueryMapper;
import com.homeschool.platform.module.leave.mapper.LeaveRequestMapper;
import com.homeschool.platform.module.leave.service.LeaveAccessService;
import com.homeschool.platform.module.notification.service.UserNotificationService;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AttendanceServiceTest {

    private final AttendanceMapper attendanceMapper = mock(AttendanceMapper.class);
    private final AttendanceQueryMapper queryMapper = mock(AttendanceQueryMapper.class);
    private final AttendanceAlertLogMapper alertLogMapper =
            mock(AttendanceAlertLogMapper.class);
    private final LeaveRequestMapper leaveMapper = mock(LeaveRequestMapper.class);
    private final LeaveAccessService leaveAccessService = mock(LeaveAccessService.class);
    private final StudentClassMapper studentClassMapper = mock(StudentClassMapper.class);
    private final StudentMapper studentMapper = mock(StudentMapper.class);
    private final ParentStudentMapper parentStudentMapper =
            mock(ParentStudentMapper.class);
    private final ParentMapper parentMapper = mock(ParentMapper.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final GradeMapper gradeMapper = mock(GradeMapper.class);
    private final SchoolClassMapper schoolClassMapper = mock(SchoolClassMapper.class);
    private final UserNotificationService notificationService =
            mock(UserNotificationService.class);

    private AttendanceService service;
    private final UserPrincipal admin = new UserPrincipal(
            1L, "admin", "", "管理员", "ENABLED", 0, List.of(RoleCodes.ADMIN));

    @BeforeEach
    void setUp() {
        service = new AttendanceService(
                attendanceMapper,
                queryMapper,
                alertLogMapper,
                leaveMapper,
                leaveAccessService,
                studentClassMapper,
                studentMapper,
                parentStudentMapper,
                parentMapper,
                userMapper,
                gradeMapper,
                schoolClassMapper,
                notificationService,
                3,
                2,
                1);
    }

    @Test
    void rejectsHistoricalAttendanceBeforeWriting() {
        AttendanceBatchRequest request = new AttendanceBatchRequest(
                1L,
                LocalDate.now().minusDays(1),
                List.of(new AttendanceRecordRequest(10L, "NORMAL", null)));

        assertThatThrownBy(() -> service.batchSave(request, admin))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("历史考勤已锁定");
    }

    @Test
    void notifiesParentOnceWhenMonthlyLateThresholdIsReached() {
        LocalDate today = LocalDate.now();
        SchoolClass schoolClass = new SchoolClass();
        schoolClass.setId(1L);
        schoolClass.setGradeId(1L);
        when(schoolClassMapper.selectById(1L)).thenReturn(schoolClass);
        StudentClass relation = new StudentClass();
        relation.setClassId(1L);
        relation.setStudentId(10L);
        relation.setStatus("CURRENT");
        when(studentClassMapper.selectList(any())).thenReturn(List.of(relation));
        when(leaveMapper.selectCount(any())).thenReturn(0L);
        when(attendanceMapper.selectCount(any())).thenReturn(3L, 0L, 0L);
        when(alertLogMapper.selectCount(any())).thenReturn(0L);
        ParentStudent relationParent = new ParentStudent();
        relationParent.setParentId(20L);
        relationParent.setStudentId(10L);
        relationParent.setStatus("ACTIVE");
        when(parentStudentMapper.selectList(any())).thenReturn(List.of(relationParent));
        Parent parent = new Parent();
        parent.setId(20L);
        parent.setUserId(30L);
        parent.setStatus("ACTIVE");
        when(parentMapper.selectBatchIds(anyCollection())).thenReturn(List.of(parent));
        Student student = new Student();
        student.setId(10L);
        student.setUserId(40L);
        when(studentMapper.selectById(10L)).thenReturn(student);
        SysUser studentUser = new SysUser();
        studentUser.setRealName("测试学生");
        when(userMapper.selectById(40L)).thenReturn(studentUser);

        int notified = service.batchSave(
                new AttendanceBatchRequest(
                        1L,
                        today,
                        List.of(new AttendanceRecordRequest(
                                10L, "LATE", "月度迟到达到阈值"))),
                admin);

        assertThat(notified).isEqualTo(1);
        verify(notificationService).createForUsers(
                eq(List.of(30L)),
                isNull(),
                eq("ATTENDANCE_ALERT"),
                eq("考勤异常提醒"),
                org.mockito.ArgumentMatchers.contains("迟到 3 次"));
        ArgumentCaptor<AttendanceAlertLog> logCaptor =
                ArgumentCaptor.forClass(AttendanceAlertLog.class);
        verify(alertLogMapper).insert(logCaptor.capture());
        assertThat(logCaptor.getValue().getAlertType()).isEqualTo("LATE");
        assertThat(logCaptor.getValue().getActualCount()).isEqualTo(3);
    }
}
