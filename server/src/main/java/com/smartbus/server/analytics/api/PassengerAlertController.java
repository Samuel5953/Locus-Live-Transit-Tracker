package com.smartbus.server.analytics.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.analytics.api.dto.TripAlertResponse;
import com.smartbus.server.analytics.application.FleetAnomalyService;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/passenger/trips")
@PreAuthorize("isAuthenticated()")
public class PassengerAlertController {

    private final FleetAnomalyService fleetAnomalyService;

    public PassengerAlertController(FleetAnomalyService fleetAnomalyService) {
        this.fleetAnomalyService = fleetAnomalyService;
    }

    @GetMapping("/{tripId}/alerts")
    public ApiResponse<List<TripAlertResponse>> alerts(@PathVariable UUID tripId) {
        return ApiResponse.ok(fleetAnomalyService.listForTrip(tripId));
    }
}
