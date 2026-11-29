package com.smartbus.server.fleet.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.fleet.api.dto.ScheduleRequest;
import com.smartbus.server.fleet.api.dto.ScheduleResponse;
import com.smartbus.server.fleet.application.ScheduleService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/operator/schedules")
@PreAuthorize("hasRole('OPERATOR')")
public class ScheduleController {

    private final ScheduleService scheduleService;

    public ScheduleController(ScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @GetMapping
    public ApiResponse<List<ScheduleResponse>> list(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(scheduleService.list(userId(principal)));
    }

    @GetMapping("/{id}")
    public ApiResponse<ScheduleResponse> get(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        return ApiResponse.ok(scheduleService.get(userId(principal), id));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ScheduleResponse>> create(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody ScheduleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(scheduleService.create(userId(principal), request), "Schedule created"));
    }

    @PutMapping("/{id}")
    public ApiResponse<ScheduleResponse> update(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody ScheduleRequest request) {
        return ApiResponse.ok(scheduleService.update(userId(principal), id, request), "Schedule updated");
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deactivate(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        scheduleService.deactivate(userId(principal), id);
        return ApiResponse.ok(null, "Schedule deactivated");
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
