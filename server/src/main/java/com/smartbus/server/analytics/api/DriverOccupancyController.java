package com.smartbus.server.analytics.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.analytics.api.dto.OccupancyReportRequest;
import com.smartbus.server.analytics.api.dto.OccupancyResponse;
import com.smartbus.server.analytics.application.OccupancyService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/driver/trips")
@PreAuthorize("hasRole('DRIVER')")
public class DriverOccupancyController {

    private final OccupancyService occupancyService;

    public DriverOccupancyController(OccupancyService occupancyService) {
        this.occupancyService = occupancyService;
    }

    @PostMapping("/{tripId}/occupancy")
    public ApiResponse<OccupancyResponse> report(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID tripId,
            @Valid @RequestBody OccupancyReportRequest request) {
        return ApiResponse.ok(
                occupancyService.report(userId(principal), tripId, request.passengerCount()),
                "Occupancy recorded");
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
