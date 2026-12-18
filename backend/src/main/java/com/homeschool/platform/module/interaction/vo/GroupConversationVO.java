package com.homeschool.platform.module.interaction.vo;

import java.time.LocalDateTime;

public record GroupConversationVO(
        Long classId,
        String gradeName,
        String className,
        String lastMessagePreview,
        LocalDateTime lastMessageAt) {
}
