package com.homeschool.platform.module.interaction.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.homeschool.platform.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("group_message")
public class GroupMessage extends BaseEntity {

    private Long classId;
    private Long senderUserId;
    private String senderRole;
    private String content;
}
