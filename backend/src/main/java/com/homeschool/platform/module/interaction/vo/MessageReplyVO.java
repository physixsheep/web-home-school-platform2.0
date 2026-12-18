package com.homeschool.platform.module.interaction.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

import com.homeschool.platform.module.file.vo.FileAttachmentVO;

@Data
public class MessageReplyVO {

    private Long id;
    private Long replierUserId;
    private String replierName;
    private String replierRole;
    private String content;
    private LocalDateTime createdAt;
    private List<FileAttachmentVO> attachments;
}

