package com.smartbus.server.notifications.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.notifications.api.dto.NotificationResponse;
import com.smartbus.server.notifications.api.dto.UnreadCountResponse;
import com.smartbus.server.notifications.application.NotificationService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
@PreAuthorize("isAuthenticated()")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ApiResponse<List<NotificationResponse>> list(
            @AuthenticationPrincipal UserDetails principal,
            @RequestParam(name = "unreadOnly", defaultValue = "false") boolean unreadOnly) {
        return ApiResponse.ok(notificationService.list(userId(principal), unreadOnly));
    }

    @GetMapping("/unread-count")
    public ApiResponse<UnreadCountResponse> unreadCount(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(new UnreadCountResponse(notificationService.unreadCount(userId(principal))));
    }

    @PatchMapping("/{notificationId}/read")
    public ApiResponse<NotificationResponse> markRead(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID notificationId) {
        return ApiResponse.ok(notificationService.markRead(userId(principal), notificationId));
    }

    @PatchMapping("/read-all")
    public ApiResponse<Map<String, Integer>> markAllRead(@AuthenticationPrincipal UserDetails principal) {
        int updated = notificationService.markAllRead(userId(principal));
        return ApiResponse.ok(Map.of("updated", updated));
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
