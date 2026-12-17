package com.homeschool.platform.module.assignment.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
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
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class AssignmentReminderService {

    public static final String BEFORE_24H = "BEFORE_24H";
    public static final String BEFORE_2H = "BEFORE_2H";
    private static final DateTimeFormatter DISPLAY_TIME =
            DateTimeFormatter.ofPattern("MM-dd HH:mm");

    private final AssignmentMapper assignmentMapper;
    private final AssignmentSubmissionMapper submissionMapper;
    private final AssignmentReminderLogMapper reminderLogMapper;
    private final StudentClassMapper studentClassMapper;
    private final StudentMapper studentMapper;
    private final UserNotificationService notificationService;

    public AssignmentReminderService(
            AssignmentMapper assignmentMapper,
            AssignmentSubmissionMapper submissionMapper,
            AssignmentReminderLogMapper reminderLogMapper,
            StudentClassMapper studentClassMapper,
            StudentMapper studentMapper,
            UserNotificationService notificationService) {
        this.assignmentMapper = assignmentMapper;
        this.submissionMapper = submissionMapper;
        this.reminderLogMapper = reminderLogMapper;
        this.studentClassMapper = studentClassMapper;
        this.studentMapper = studentMapper;
        this.notificationService = notificationService;
    }

    @Scheduled(
            fixedDelayString = "${app.assignment.reminder-scan-ms:300000}",
            initialDelayString = "${app.assignment.reminder-initial-delay-ms:60000}")
    @Transactional
    public void scheduledScan() {
        processDue(LocalDateTime.now());
    }

    @Transactional
    public int processDue(LocalDateTime now) {
        List<Assignment> assignments = assignmentMapper.selectList(
                Wrappers.<Assignment>lambdaQuery()
                        .eq(Assignment::getStatus, "PUBLISHED")
                        .gt(Assignment::getDeadline, now));
        int notifiedUsers = 0;
        for (Assignment assignment : assignments) {
            List<String> milestones = dueMilestones(assignment, now);
            for (String reminderType : milestones) {
                if (alreadySent(assignment.getId(), reminderType)) {
                    continue;
                }
                List<Long> userIds = unsubmittedUserIds(assignment);
                String title;
                String content;
                if (BEFORE_2H.equals(reminderType)) {
                    title = "作业即将截止：" + assignment.getTitle();
                    content = "作业《" + assignment.getTitle() + "》将于 "
                            + assignment.getDeadline().format(DISPLAY_TIME)
                            + " 截止，请尽快提交。";
                } else {
                    title = "作业截止提醒：" + assignment.getTitle();
                    content = "作业《" + assignment.getTitle() + "》将在 24 小时内截止，"
                            + "截止时间为 " + assignment.getDeadline().format(DISPLAY_TIME) + "。";
                }
                notificationService.createForUsers(
                        userIds,
                        null,
                        "ASSIGNMENT_REMINDER",
                        title,
                        content);
                AssignmentReminderLog log = new AssignmentReminderLog();
                log.setAssignmentId(assignment.getId());
                log.setReminderType(reminderType);
                log.setSentAt(now);
                reminderLogMapper.insert(log);
                notifiedUsers += userIds.size();
            }
        }
        return notifiedUsers;
    }

    private List<String> dueMilestones(Assignment assignment, LocalDateTime now) {
        List<String> result = new ArrayList<>();
        LocalDateTime deadline = assignment.getDeadline();
        LocalDateTime before2h = deadline.minusHours(2);
        LocalDateTime before24h = deadline.minusHours(24);
        if (!now.isBefore(before2h) && now.isBefore(deadline)) {
            result.add(BEFORE_2H);
        } else if (!now.isBefore(before24h) && now.isBefore(before2h)) {
            result.add(BEFORE_24H);
        }
        return result;
    }

    private boolean alreadySent(Long assignmentId, String reminderType) {
        return reminderLogMapper.selectCount(
                Wrappers.<AssignmentReminderLog>lambdaQuery()
                        .eq(AssignmentReminderLog::getAssignmentId, assignmentId)
                        .eq(AssignmentReminderLog::getReminderType, reminderType)) > 0;
    }

    private List<Long> unsubmittedUserIds(Assignment assignment) {
        List<Long> studentIds = new ArrayList<>(
                studentClassMapper.selectList(
                                Wrappers.<StudentClass>lambdaQuery()
                                        .eq(StudentClass::getClassId, assignment.getClassId())
                                        .eq(StudentClass::getStatus, "CURRENT"))
                        .stream()
                        .map(StudentClass::getStudentId)
                        .distinct()
                        .toList());
        if (studentIds.isEmpty()) {
            return List.of();
        }
        Set<Long> submitted = new HashSet<>();
        submissionMapper.selectList(
                        Wrappers.<AssignmentSubmission>lambdaQuery()
                                .eq(AssignmentSubmission::getAssignmentId, assignment.getId()))
                .stream()
                .filter(item -> !"RETURNED".equals(item.getStatus()))
                .forEach(item -> submitted.add(item.getStudentId()));
        studentIds.removeIf(submitted::contains);
        if (studentIds.isEmpty()) {
            return List.of();
        }
        return studentMapper.selectBatchIds(studentIds).stream()
                .filter(student -> "ACTIVE".equals(student.getStatus()))
                .map(Student::getUserId)
                .distinct()
                .toList();
    }
}
