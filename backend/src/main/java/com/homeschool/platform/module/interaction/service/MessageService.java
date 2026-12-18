package com.homeschool.platform.module.interaction.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.homeschool.platform.common.api.PageResponse;
import com.homeschool.platform.common.constant.RoleCodes;
import com.homeschool.platform.common.exception.BusinessException;
import com.homeschool.platform.module.file.entity.FileAttachment;
import com.homeschool.platform.module.file.mapper.FileAttachmentMapper;
import com.homeschool.platform.module.file.vo.FileAttachmentVO;
import com.homeschool.platform.module.interaction.dto.MessageCreateRequest;
import com.homeschool.platform.module.interaction.dto.MessageQuery;
import com.homeschool.platform.module.interaction.dto.MessageReplyRequest;
import com.homeschool.platform.module.interaction.dto.GroupMessageRequest;
import com.homeschool.platform.module.interaction.entity.GroupMessage;
import com.homeschool.platform.module.interaction.entity.InteractionMessage;
import com.homeschool.platform.module.interaction.entity.MessageReply;
import com.homeschool.platform.module.interaction.mapper.GroupMessageMapper;
import com.homeschool.platform.module.interaction.mapper.InteractionMessageMapper;
import com.homeschool.platform.module.interaction.mapper.MessageQueryMapper;
import com.homeschool.platform.module.interaction.mapper.MessageReplyMapper;
import com.homeschool.platform.module.interaction.vo.MessageDetailVO;
import com.homeschool.platform.module.interaction.vo.MessageReplyVO;
import com.homeschool.platform.module.interaction.vo.MessageVO;
import com.homeschool.platform.module.interaction.vo.GroupChatVO;
import com.homeschool.platform.module.interaction.vo.GroupConversationVO;
import com.homeschool.platform.module.interaction.vo.GroupMessageVO;
import com.homeschool.platform.module.organization.entity.Student;
import com.homeschool.platform.module.organization.entity.StudentClass;
import com.homeschool.platform.module.organization.entity.Teacher;
import com.homeschool.platform.module.organization.vo.EntityOptionVO;
import com.homeschool.platform.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class MessageService {

    private final InteractionMessageMapper messageMapper;
    private final MessageReplyMapper replyMapper;
    private final GroupMessageMapper groupMessageMapper;
    private final MessageQueryMapper queryMapper;
    private final MessageAccessService accessService;
    private final FileAttachmentMapper attachmentMapper;

    public MessageService(
            InteractionMessageMapper messageMapper,
            MessageReplyMapper replyMapper,
            GroupMessageMapper groupMessageMapper,
            MessageQueryMapper queryMapper,
            MessageAccessService accessService,
            FileAttachmentMapper attachmentMapper) {
        this.messageMapper = messageMapper;
        this.replyMapper = replyMapper;
        this.groupMessageMapper = groupMessageMapper;
        this.queryMapper = queryMapper;
        this.accessService = accessService;
        this.attachmentMapper = attachmentMapper;
    }

    public PageResponse<MessageVO> minePage(MessageQuery query, UserPrincipal principal) {
        validateQuery(query);
        query.setKeyword(trimToNull(query.getKeyword()));
        var result = queryMapper.selectMinePage(
                new Page<>(query.normalizedPage(), query.normalizedSize()),
                query,
                principal.getUserId());
        result.getRecords().forEach(this::attachMessageFiles);
        return PageResponse.from(result);
    }

    public PageResponse<MessageVO> receivedPage(MessageQuery query, UserPrincipal principal) {
        validateQuery(query);
        query.setKeyword(trimToNull(query.getKeyword()));
        boolean admin = principal.getRoles().contains(RoleCodes.ADMIN);
        Long teacherId = null;
        if (!admin) {
            teacherId = accessService.requireTeacher(principal).getId();
        }
        var result = queryMapper.selectReceivedPage(
                new Page<>(query.normalizedPage(), query.normalizedSize()),
                query,
                teacherId,
                admin);
        result.getRecords().forEach(this::attachMessageFiles);
        return PageResponse.from(result);
    }

    public List<EntityOptionVO> teacherOptions(
            Long studentId,
            UserPrincipal principal) {
        Student student = accessService.resolveCreateStudent(principal, studentId);
        accessService.currentClass(student.getId());
        return queryMapper.selectTeacherOptions(student.getId());
    }

    public MessageDetailVO detail(Long messageId, UserPrincipal principal) {
        InteractionMessage message = requireMessage(messageId);
        accessService.requireParticipant(message, principal);
        MessageVO view = queryMapper.selectDetail(messageId);
        if (view == null) {
            throw new BusinessException(404, "留言会话不存在");
        }
        attachMessageFiles(view);
        List<MessageReplyVO> replies = queryMapper.selectReplies(messageId);
        replies.forEach(this::attachReplyFiles);
        return new MessageDetailVO(view, replies);
    }

    @Transactional
    public Long create(MessageCreateRequest request, UserPrincipal principal) {
        if (!StringUtils.hasText(request.content())
                && (request.attachmentIds() == null || request.attachmentIds().isEmpty())) {
            throw new BusinessException("请填写留言内容或上传图片、文件");
        }
        Student student = accessService.resolveCreateStudent(
                principal,
                request.studentId());
        StudentClass current = accessService.currentClass(student.getId());
        accessService.requireTeacherForClass(request.teacherId(), current.getClassId());
        String senderRole = principal.getRoles().contains(RoleCodes.PARENT)
                ? RoleCodes.PARENT
                : RoleCodes.STUDENT;

        InteractionMessage message = new InteractionMessage();
        message.setSenderUserId(principal.getUserId());
        message.setSenderRole(senderRole);
        message.setStudentId(student.getId());
        message.setClassId(current.getClassId());
        message.setReceiverTeacherId(request.teacherId());
        message.setSubject(request.subject().trim());
        message.setContent(StringUtils.hasText(request.content())
                ? request.content().trim()
                : "");
        message.setStatus("UNREAD");
        messageMapper.insert(message);
        syncAttachments(
                "MESSAGE",
                message.getId(),
                principal.getUserId(),
                request.attachmentIds());
        return message.getId();
    }

    @Transactional
    public void markRead(Long messageId, UserPrincipal principal) {
        InteractionMessage message = requireMessage(messageId);
        if (!principal.getRoles().contains(RoleCodes.TEACHER)) {
            throw new BusinessException(403, "只有接收教师可以标记留言已读");
        }
        Teacher teacher = accessService.requireTeacher(principal);
        if (!teacher.getId().equals(message.getReceiverTeacherId())) {
            throw new BusinessException(403, "只能标记本人接收的留言");
        }
        if ("UNREAD".equals(message.getStatus())) {
            message.setStatus("READ");
            messageMapper.updateById(message);
        }
    }

    @Transactional
    public void reply(
            Long messageId,
            MessageReplyRequest request,
            UserPrincipal principal) {
        if (!StringUtils.hasText(request.content())
                && (request.attachmentIds() == null || request.attachmentIds().isEmpty())) {
            throw new BusinessException("请填写回复内容或上传图片、文件");
        }
        InteractionMessage message = requireMessage(messageId);
        accessService.requireParticipant(message, principal);
        if ("CLOSED".equals(message.getStatus())) {
            throw new BusinessException(409, "留言会话已关闭");
        }
        String replierRole;
        if (principal.getRoles().contains(RoleCodes.TEACHER)) {
            Teacher teacher = accessService.requireTeacher(principal);
            if (!teacher.getId().equals(message.getReceiverTeacherId())) {
                throw new BusinessException(403, "只能回复本人接收的留言");
            }
            replierRole = RoleCodes.TEACHER;
            message.setStatus("REPLIED");
        } else if (message.getSenderUserId().equals(principal.getUserId())) {
            replierRole = message.getSenderRole();
            message.setStatus("UNREAD");
        } else {
            throw new BusinessException(403, "没有权限回复该留言");
        }

        MessageReply reply = new MessageReply();
        reply.setMessageId(messageId);
        reply.setReplierUserId(principal.getUserId());
        reply.setReplierRole(replierRole);
        reply.setContent(StringUtils.hasText(request.content())
                ? request.content().trim()
                : "");
        replyMapper.insert(reply);
        syncAttachments(
                "MESSAGE_REPLY",
                reply.getId(),
                principal.getUserId(),
                request.attachmentIds());
        message.setLastReplyAt(reply.getCreatedAt() == null
                ? LocalDateTime.now()
                : reply.getCreatedAt());
        messageMapper.updateById(message);
    }

    public List<GroupConversationVO> groupConversations(UserPrincipal principal) {
        boolean admin = principal.getRoles().contains(RoleCodes.ADMIN);
        List<Long> classIds = admin
                ? List.of()
                : accessService.accessibleGroupClassIds(principal);
        if (!admin && classIds.isEmpty()) {
            return List.of();
        }
        return queryMapper.selectGroupConversations(classIds, admin);
    }

    public GroupChatVO groupChat(
            Long classId,
            int limit,
            UserPrincipal principal) {
        accessService.requireGroupAccess(classId, principal);
        boolean admin = principal.getRoles().contains(RoleCodes.ADMIN);
        List<Long> classIds = admin
                ? List.of()
                : accessService.accessibleGroupClassIds(principal);
        GroupConversationVO conversation = queryMapper
                .selectGroupConversations(classIds, admin)
                .stream()
                .filter(item -> item.classId().equals(classId))
                .findFirst()
                .orElseThrow(() -> new BusinessException(404, "班级群聊不存在"));
        int safeLimit = Math.min(500, Math.max(20, limit));
        List<GroupMessageVO> messages =
                queryMapper.selectGroupMessages(classId, safeLimit);
        messages.forEach(this::attachGroupMessageFiles);
        return new GroupChatVO(conversation, messages);
    }

    @Transactional
    public Long createGroupMessage(
            Long classId,
            GroupMessageRequest request,
            UserPrincipal principal) {
        if (!StringUtils.hasText(request.content())
                && (request.attachmentIds() == null || request.attachmentIds().isEmpty())) {
            throw new BusinessException("请填写群聊内容或上传图片、文件");
        }
        String senderRole =
                accessService.requireGroupSenderRole(classId, principal);
        GroupMessage message = new GroupMessage();
        message.setClassId(classId);
        message.setSenderUserId(principal.getUserId());
        message.setSenderRole(senderRole);
        message.setContent(StringUtils.hasText(request.content())
                ? request.content().trim()
                : "");
        groupMessageMapper.insert(message);
        syncAttachments(
                "GROUP_MESSAGE",
                message.getId(),
                principal.getUserId(),
                request.attachmentIds());
        return message.getId();
    }

    @Transactional
    public void close(Long messageId, UserPrincipal principal) {
        InteractionMessage message = requireMessage(messageId);
        if (!principal.getRoles().contains(RoleCodes.TEACHER)) {
            throw new BusinessException(403, "只有接收教师可以关闭留言");
        }
        Teacher teacher = accessService.requireTeacher(principal);
        if (!teacher.getId().equals(message.getReceiverTeacherId())) {
            throw new BusinessException(403, "只能关闭本人接收的留言");
        }
        if ("CLOSED".equals(message.getStatus())) {
            return;
        }
        message.setStatus("CLOSED");
        message.setClosedAt(LocalDateTime.now());
        messageMapper.updateById(message);
    }

    private void syncAttachments(
            String bizType,
            Long bizId,
            Long uploaderId,
            List<Long> requestedIds) {
        Set<Long> targetIds = requestedIds == null
                ? new LinkedHashSet<>()
                : new LinkedHashSet<>(requestedIds);
        List<FileAttachment> existing = attachmentMapper.selectList(
                Wrappers.<FileAttachment>lambdaQuery()
                        .eq(FileAttachment::getBizType, bizType)
                        .eq(FileAttachment::getBizId, bizId)
                        .eq(FileAttachment::getStatus, "BOUND"));
        for (FileAttachment attachment : existing) {
            if (!targetIds.contains(attachment.getId())) {
                attachment.setStatus("DELETED");
                attachmentMapper.updateById(attachment);
            }
        }
        for (Long attachmentId : targetIds) {
            FileAttachment attachment = attachmentMapper.selectById(attachmentId);
            if (attachment == null) {
                throw new BusinessException(404, "附件不存在：" + attachmentId);
            }
            boolean tempOwned = "TEMP".equals(attachment.getStatus())
                    && attachment.getUploaderUserId().equals(uploaderId);
            boolean alreadyBound = "BOUND".equals(attachment.getStatus())
                    && bizType.equals(attachment.getBizType())
                    && bizId.equals(attachment.getBizId());
            if (!tempOwned && !alreadyBound) {
                throw new BusinessException(403, "附件无权绑定到当前消息");
            }
            attachment.setBizType(bizType);
            attachment.setBizId(bizId);
            attachment.setStatus("BOUND");
            attachmentMapper.updateById(attachment);
        }
    }

    private void attachMessageFiles(MessageVO message) {
        message.setAttachments(attachmentMapper.selectList(
                        Wrappers.<FileAttachment>lambdaQuery()
                                .eq(FileAttachment::getBizType, "MESSAGE")
                                .eq(FileAttachment::getBizId, message.getId())
                                .eq(FileAttachment::getStatus, "BOUND")
                                .orderByAsc(FileAttachment::getId))
                .stream()
                .map(this::toAttachmentVO)
                .toList());
    }

    private void attachReplyFiles(MessageReplyVO reply) {
        reply.setAttachments(attachmentMapper.selectList(
                        Wrappers.<FileAttachment>lambdaQuery()
                                .eq(FileAttachment::getBizType, "MESSAGE_REPLY")
                                .eq(FileAttachment::getBizId, reply.getId())
                                .eq(FileAttachment::getStatus, "BOUND")
                                .orderByAsc(FileAttachment::getId))
                .stream()
                .map(this::toAttachmentVO)
                .toList());
    }

    private void attachGroupMessageFiles(GroupMessageVO message) {
        message.setAttachments(attachmentMapper.selectList(
                        Wrappers.<FileAttachment>lambdaQuery()
                                .eq(FileAttachment::getBizType, "GROUP_MESSAGE")
                                .eq(FileAttachment::getBizId, message.getId())
                                .eq(FileAttachment::getStatus, "BOUND")
                                .orderByAsc(FileAttachment::getId))
                .stream()
                .map(this::toAttachmentVO)
                .toList());
    }

    private FileAttachmentVO toAttachmentVO(FileAttachment attachment) {
        return new FileAttachmentVO(
                attachment.getId(),
                attachment.getOriginalName(),
                attachment.getExtension(),
                attachment.getMimeType(),
                attachment.getFileSize());
    }

    private InteractionMessage requireMessage(Long messageId) {
        InteractionMessage message = messageMapper.selectById(messageId);
        if (message == null) {
            throw new BusinessException(404, "留言会话不存在");
        }
        return message;
    }

    private void validateQuery(MessageQuery query) {
        if (StringUtils.hasText(query.getStatus())
                && !Set.of("UNREAD", "READ", "REPLIED", "CLOSED")
                .contains(query.getStatus())) {
            throw new BusinessException("留言状态筛选值不正确");
        }
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}

