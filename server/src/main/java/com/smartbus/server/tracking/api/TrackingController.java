package com.smartbus.server.tracking.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.tracking.api.dto.LiveTripResponse;
import com.smartbus.server.tracking.application.TrackingService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tracking")
@PreAuthorize("isAuthenticated()")
public class TrackingController {

    private final TrackingService trackingService;

    public TrackingController(TrackingService trackingService) {
        this.trackingService = trackingService;
    }

    @GetMapping("/live")
    public ApiResponse<List<LiveTripResponse>> live(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(trackingService.live(principal));
    }
}
