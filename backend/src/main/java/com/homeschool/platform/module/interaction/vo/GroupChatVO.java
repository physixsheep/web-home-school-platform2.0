package com.homeschool.platform.module.interaction.vo;

import java.util.List;

public record GroupChatVO(
        GroupConversationVO conversation,
        List<GroupMessageVO> messages) {
}
