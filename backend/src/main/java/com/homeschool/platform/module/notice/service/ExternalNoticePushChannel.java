package com.homeschool.platform.module.notice.service;

import java.util.Collection;

public interface ExternalNoticePushChannel {

    void send(
            Long noticeId,
            Collection<Long> userIds,
            String title,
            String content);
}
