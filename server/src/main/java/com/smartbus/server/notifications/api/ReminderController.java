package com.smartbus.server.notifications.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.notifications.api.dto.ReminderRequest;
import com.smartbus.server.notifications.api.dto.ReminderResponse;
import com.smartbus.server.notifications.application.ReminderService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/passenger/reminders")
@PreAuthorize("isAuthenticated()")
public class ReminderController {

    private final ReminderService reminderService;

    public ReminderController(ReminderService reminderService) {
        this.reminderService = reminderService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ReminderResponse>> create(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody ReminderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(reminderService.create(userId(principal), request), "Reminder created"));
    }

    @GetMapping
    public ApiResponse<List<ReminderResponse>> list(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(reminderService.list(userId(principal)));
    }

    @PostMapping("/{reminderId}/cancel")
    public ApiResponse<ReminderResponse> cancel(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID reminderId) {
        return ApiResponse.ok(reminderService.cancel(userId(principal), reminderId), "Reminder cancelled");
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
