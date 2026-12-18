package com.homeschool.platform.module.interaction.vo;

import com.homeschool.platform.module.file.vo.FileAttachmentVO;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class GroupMessageVO {

    private Long id;
    private Long classId;
    private Long senderUserId;
    private String senderName;
    private String senderRole;
    private String content;
    private List<FileAttachmentVO> attachments;
    private LocalDateTime createdAt;
}
