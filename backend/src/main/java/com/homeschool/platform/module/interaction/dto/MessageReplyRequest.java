package com.homeschool.platform.module.interaction.dto;

import jakarta.validation.constraints.Size;

import java.util.List;

public record MessageReplyRequest(
        @Size(max = 10000, message = "回复内容不能超过 10000 个字符")
        String content,

        @Size(max = 10, message = "每次最多上传 10 个图片或文件")
        List<Long> attachmentIds) {
}

