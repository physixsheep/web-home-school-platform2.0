package com.homeschool.platform.module.notification.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.homeschool.platform.common.api.PageResponse;
import com.homeschool.platform.common.exception.BusinessException;
import com.homeschool.platform.module.notification.entity.UserNotification;
import com.homeschool.platform.module.notification.mapper.UserNotificationMapper;
import com.homeschool.platform.module.notification.vo.UserNotificationVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;

@Service
public class UserNotificationService {

    private final UserNotificationMapper notificationMapper;

    public UserNotificationService(UserNotificationMapper notificationMapper) {
        this.notificationMapper = notificationMapper;
    }

    @Transactional
    public void createForUsers(
            Collection<Long> userIds,
            Long noticeId,
            String notificationType,
            String title,
            String content) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        for (Long userId : userIds) {
            UserNotification notification = new UserNotification();
            notification.setUserId(userId);
            notification.setNoticeId(noticeId);
            notification.setNotificationType(notificationType);
            notification.setTitle(truncate(title, 200));
            notification.setContent(truncate(content, 500));
            notification.setIsRead(0);
            notificationMapper.insert(notification);
        }
    }

    public PageResponse<UserNotificationVO> page(Long userId, long page, long size) {
        Page<UserNotification> query = new Page<>(
                Math.max(1, page),
                Math.min(50, Math.max(1, size)));
        IPage<UserNotification> result = notificationMapper.selectPage(
                query,
                Wrappers.<UserNotification>lambdaQuery()
                        .eq(UserNotification::getUserId, userId)
                        .orderByDesc(UserNotification::getCreatedAt)
                        .orderByDesc(UserNotification::getId));
        return new PageResponse<>(
                result.getRecords().stream().map(this::toVO).toList(),
                result.getTotal(),
                page,
                size);
    }

    public long unreadCount(Long userId) {
        return notificationMapper.selectCount(
                Wrappers.<UserNotification>lambdaQuery()
                        .eq(UserNotification::getUserId, userId)
                        .eq(UserNotification::getIsRead, 0));
    }

    @Transactional
    public void markRead(Long userId, Long notificationId) {
        UserNotification notification = notificationMapper.selectById(notificationId);
        if (notification == null || !notification.getUserId().equals(userId)) {
            throw new BusinessException(404, "消息不存在");
        }
        if (Integer.valueOf(0).equals(notification.getIsRead())) {
            notification.setIsRead(1);
            notification.setReadAt(LocalDateTime.now());
            notificationMapper.updateById(notification);
        }
    }

    @Transactional
    public void markAllRead(Long userId) {
        UserNotification patch = new UserNotification();
        patch.setIsRead(1);
        patch.setReadAt(LocalDateTime.now());
        notificationMapper.update(
                patch,
                Wrappers.<UserNotification>lambdaUpdate()
                        .eq(UserNotification::getUserId, userId)
                        .eq(UserNotification::getIsRead, 0));
    }

    public void markNoticeRead(Long userId, Long noticeId) {
        notificationMapper.markNoticeRead(userId, noticeId);
    }

    public void markNoticeWithdrawn(Long noticeId) {
        notificationMapper.markAllByNotice(noticeId);
    }

    private UserNotificationVO toVO(UserNotification item) {
        return new UserNotificationVO(
                item.getId(),
                item.getNoticeId(),
                item.getNotificationType(),
                item.getTitle(),
                item.getContent(),
                item.getIsRead(),
                item.getReadAt(),
                item.getCreatedAt());
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
