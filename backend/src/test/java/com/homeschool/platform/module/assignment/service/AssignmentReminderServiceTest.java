package com.homeschool.platform.module.assignment.service;

import com.homeschool.platform.module.assignment.entity.Assignment;
import com.homeschool.platform.module.assignment.entity.AssignmentReminderLog;
import com.homeschool.platform.module.assignment.entity.AssignmentSubmission;
import com.homeschool.platform.module.assignment.mapper.AssignmentMapper;
import com.homeschool.platform.module.assignment.mapper.AssignmentReminderLogMapper;
import com.homeschool.platform.module.assignment.mapper.AssignmentSubmissionMapper;
import com.homeschool.platform.module.notification.service.UserNotificationService;
import com.homeschool.platform.module.organization.entity.Student;
import com.homeschool.platform.module.organization.entity.StudentClass;
import com.homeschool.platform.module.organization.mapper.StudentClassMapper;
import com.homeschool.platform.module.organization.mapper.StudentMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AssignmentReminderServiceTest {

    private final AssignmentMapper assignmentMapper = mock(AssignmentMapper.class);
    private final AssignmentSubmissionMapper submissionMapper =
            mock(AssignmentSubmissionMapper.class);
    private final AssignmentReminderLogMapper reminderLogMapper =
            mock(AssignmentReminderLogMapper.class);
    private final StudentClassMapper studentClassMapper = mock(StudentClassMapper.class);
    private final StudentMapper studentMapper = mock(StudentMapper.class);
    private final UserNotificationService notificationService =
            mock(UserNotificationService.class);

    private AssignmentReminderService service;

    @BeforeEach
    void setUp() {
        service = new AssignmentReminderService(
                assignmentMapper,
                submissionMapper,
                reminderLogMapper,
                studentClassMapper,
                studentMapper,
                notificationService);
    }

    @Test
    void remindsOnlyUnsubmittedStudentsTwoHoursBeforeDeadline() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 17, 10, 0);
        Assignment assignment = publishedAssignment(1L, now.plusHours(1));
        when(assignmentMapper.selectList(any())).thenReturn(List.of(assignment));
        when(reminderLogMapper.selectCount(any())).thenReturn(0L);
        when(studentClassMapper.selectList(any())).thenReturn(List.of(
                studentClass(10L),
                studentClass(11L),
                studentClass(12L)));
        when(submissionMapper.selectList(any())).thenReturn(List.of(
                submission(10L, "SUBMITTED"),
                submission(11L, "RETURNED")));
        when(studentMapper.selectBatchIds(anyCollection())).thenReturn(List.of(
                student(11L, 1001L),
                student(12L, 1002L)));

        int notified = service.processDue(now);

        assertThat(notified).isEqualTo(2);
        verify(notificationService).createForUsers(
                eq(List.of(1001L, 1002L)),
                isNull(),
                eq("ASSIGNMENT_REMINDER"),
                anyString(),
                anyString());
        ArgumentCaptor<AssignmentReminderLog> logCaptor =
                ArgumentCaptor.forClass(AssignmentReminderLog.class);
        verify(reminderLogMapper).insert(logCaptor.capture());
        assertThat(logCaptor.getValue().getReminderType())
                .isEqualTo(AssignmentReminderService.BEFORE_2H);
        assertThat(logCaptor.getValue().getSentAt()).isEqualTo(now);
    }

    @Test
    void doesNotRepeatAnAlreadySentReminder() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 17, 10, 0);
        when(assignmentMapper.selectList(any()))
                .thenReturn(List.of(publishedAssignment(2L, now.plusHours(20))));
        when(reminderLogMapper.selectCount(any())).thenReturn(1L);

        int notified = service.processDue(now);

        assertThat(notified).isZero();
        verifyNoInteractions(notificationService);
        verify(reminderLogMapper, never()).insert(any(AssignmentReminderLog.class));
    }

    @Test
    void ignoresAssignmentsOutsideReminderWindows() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 17, 10, 0);
        when(assignmentMapper.selectList(any()))
                .thenReturn(List.of(publishedAssignment(3L, now.plusHours(30))));

        int notified = service.processDue(now);

        assertThat(notified).isZero();
        verify(reminderLogMapper, never()).selectCount(any());
        verifyNoInteractions(notificationService);
    }

    private Assignment publishedAssignment(Long id, LocalDateTime deadline) {
        Assignment assignment = new Assignment();
        assignment.setId(id);
        assignment.setClassId(8L);
        assignment.setTitle("期中复习作业");
        assignment.setStatus("PUBLISHED");
        assignment.setDeadline(deadline);
        return assignment;
    }

    private StudentClass studentClass(Long studentId) {
        StudentClass relation = new StudentClass();
        relation.setStudentId(studentId);
        relation.setClassId(8L);
        relation.setStatus("CURRENT");
        return relation;
    }

    private AssignmentSubmission submission(Long studentId, String status) {
        AssignmentSubmission submission = new AssignmentSubmission();
        submission.setAssignmentId(1L);
        submission.setStudentId(studentId);
        submission.setStatus(status);
        return submission;
    }

    private Student student(Long id, Long userId) {
        Student student = new Student();
        student.setId(id);
        student.setUserId(userId);
        student.setStatus("ACTIVE");
        return student;
    }
}
