package com.smartbus.server.tracking.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.tracking.api.dto.DemoStartResponse;
import com.smartbus.server.tracking.application.DemoTrackingService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/demo")
@PreAuthorize("hasRole('ADMIN')")
public class DemoTrackingController {

    private final DemoTrackingService demoTrackingService;

    public DemoTrackingController(DemoTrackingService demoTrackingService) {
        this.demoTrackingService = demoTrackingService;
    }

    @PostMapping("/tracking")
    public ApiResponse<DemoStartResponse> start() {
        return ApiResponse.ok(demoTrackingService.start(), "Demo tracking started");
    }
}
