package com.homeschool.platform.module.notification.controller;

import com.homeschool.platform.common.api.ApiResponse;
import com.homeschool.platform.common.api.PageResponse;
import com.homeschool.platform.module.notification.service.UserNotificationService;
import com.homeschool.platform.module.notification.vo.UserNotificationVO;
import com.homeschool.platform.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "站内消息通知")
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final UserNotificationService notificationService;

    public NotificationController(UserNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Operation(summary = "分页查询我的站内消息")
    @GetMapping("/my")
    public ApiResponse<PageResponse<UserNotificationVO>> myNotifications(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(
                notificationService.page(principal.getUserId(), page, size));
    }

    @Operation(summary = "查询我的未读消息数量")
    @GetMapping("/unread-count")
    public ApiResponse<Long> unreadCount(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(
                notificationService.unreadCount(principal.getUserId()));
    }

    @Operation(summary = "标记消息已读")
    @PostMapping("/{notificationId}/read")
    public ApiResponse<Void> markRead(
            @PathVariable Long notificationId,
            @AuthenticationPrincipal UserPrincipal principal) {
        notificationService.markRead(principal.getUserId(), notificationId);
        return ApiResponse.success();
    }

    @Operation(summary = "全部标记已读")
    @PostMapping("/read-all")
    public ApiResponse<Void> markAllRead(
            @AuthenticationPrincipal UserPrincipal principal) {
        notificationService.markAllRead(principal.getUserId());
        return ApiResponse.success();
    }
}
