package com.smartbus.server.analytics.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.analytics.api.dto.OccupancyResponse;
import com.smartbus.server.analytics.application.OccupancyService;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/passenger/trips")
@PreAuthorize("isAuthenticated()")
public class PassengerOccupancyController {

    private final OccupancyService occupancyService;

    public PassengerOccupancyController(OccupancyService occupancyService) {
        this.occupancyService = occupancyService;
    }

    @GetMapping("/{tripId}/occupancy")
    public ApiResponse<OccupancyResponse> occupancy(@PathVariable UUID tripId) {
        return ApiResponse.ok(occupancyService.predict(tripId));
    }
}
