package com.homeschool.platform.module.notification.vo;

import java.time.LocalDateTime;

public record UserNotificationVO(
        Long id,
        Long noticeId,
        String notificationType,
        String title,
        String content,
        Integer isRead,
        LocalDateTime readAt,
        LocalDateTime createdAt) {
}
