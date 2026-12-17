package com.homeschool.platform.module.notice.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.homeschool.platform.module.notice.entity.Notice;
import com.homeschool.platform.module.notice.entity.NoticeReadRecord;
import com.homeschool.platform.module.notice.mapper.NoticeReadMapper;
import com.homeschool.platform.module.notice.mapper.NoticeRecipientMapper;
import com.homeschool.platform.module.notification.service.UserNotificationService;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class NoticePushService {

    public static final String TYPE_PUBLISHED = "NOTICE_PUBLISHED";
    public static final String TYPE_REMINDER = "NOTICE_REMINDER";

    private final NoticeRecipientMapper recipientMapper;
    private final NoticeReadMapper noticeReadMapper;
    private final UserNotificationService notificationService;
    private final List<ExternalNoticePushChannel> externalChannels;

    public NoticePushService(
            NoticeRecipientMapper recipientMapper,
            NoticeReadMapper noticeReadMapper,
            UserNotificationService notificationService,
            List<ExternalNoticePushChannel> externalChannels) {
        this.recipientMapper = recipientMapper;
        this.noticeReadMapper = noticeReadMapper;
        this.notificationService = notificationService;
        this.externalChannels = externalChannels;
    }

    public void pushPublished(Notice notice) {
        List<Long> recipients = resolveRecipients(notice);
        recipients.remove(notice.getPublisherId());
        if (recipients.isEmpty()) {
            return;
        }
        String title = prefix(notice, "新通知：");
        String summary = summary(notice);
        notificationService.createForUsers(
                recipients,
                notice.getId(),
                TYPE_PUBLISHED,
                title,
                summary);
        pushExternal(notice.getId(), recipients, title, summary);
    }

    public int remindUnread(Notice notice) {
        List<Long> recipients = resolveRecipients(notice);
        recipients.remove(notice.getPublisherId());
        Set<Long> readUserIds = new HashSet<>();
        noticeReadMapper.selectList(
                        Wrappers.<NoticeReadRecord>lambdaQuery()
                                .eq(NoticeReadRecord::getNoticeId, notice.getId()))
                .forEach(item -> readUserIds.add(item.getUserId()));
        recipients.removeIf(readUserIds::contains);
        if (recipients.isEmpty()) {
            return 0;
        }
        String title = prefix(notice, "通知提醒：");
        String summary = summary(notice);
        notificationService.createForUsers(
                recipients,
                notice.getId(),
                TYPE_REMINDER,
                title,
                summary);
        pushExternal(notice.getId(), recipients, title, summary);
        return recipients.size();
    }

    private List<Long> resolveRecipients(Notice notice) {
        List<Long> ids = switch (notice.getScopeType()) {
            case "GRADE" -> recipientMapper.selectGradeRecipients(notice.getGradeId());
            case "CLASS" -> recipientMapper.selectClassRecipients(notice.getClassId());
            default -> recipientMapper.selectAllRecipients();
        };
        return new ArrayList<>(ids);
    }

    private void pushExternal(
            Long noticeId,
            List<Long> userIds,
            String title,
            String content) {
        for (ExternalNoticePushChannel channel : externalChannels) {
            channel.send(noticeId, userIds, title, content);
        }
    }

    private String prefix(Notice notice, String prefix) {
        return (Integer.valueOf(1).equals(notice.getIsTop()) ? "[置顶] " : "")
                + prefix + notice.getTitle();
    }

    private String summary(Notice notice) {
        return Jsoup.parse(notice.getContent() == null ? "" : notice.getContent()).text();
    }
}
