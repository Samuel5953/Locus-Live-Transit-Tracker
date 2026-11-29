package com.smartbus.server.passenger.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.passenger.api.dto.RouteDetailResponse;
import com.smartbus.server.passenger.api.dto.StopSummaryResponse;
import com.smartbus.server.passenger.api.dto.TripEtaResponse;
import com.smartbus.server.passenger.api.dto.TripSearchResultResponse;
import com.smartbus.server.passenger.application.PassengerDiscoveryService;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/passenger")
@PreAuthorize("isAuthenticated()")
public class PassengerDiscoveryController {

    private final PassengerDiscoveryService discoveryService;

    public PassengerDiscoveryController(PassengerDiscoveryService discoveryService) {
        this.discoveryService = discoveryService;
    }

    @GetMapping("/stops")
    public ApiResponse<List<StopSummaryResponse>> stops(
            @RequestParam(name = "query", required = false) String query) {
        return ApiResponse.ok(discoveryService.searchStops(query));
    }

    @GetMapping("/search")
    public ApiResponse<List<TripSearchResultResponse>> search(
            @RequestParam UUID originStopId,
            @RequestParam UUID destinationStopId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.ok(discoveryService.searchTrips(originStopId, destinationStopId, date));
    }

    @GetMapping("/routes/{routeId}")
    public ApiResponse<RouteDetailResponse> route(@PathVariable UUID routeId) {
        return ApiResponse.ok(discoveryService.routeDetail(routeId));
    }

    @GetMapping("/trips/{tripId}/eta")
    public ApiResponse<TripEtaResponse> tripEta(
            @PathVariable UUID tripId,
            @RequestParam UUID destinationStopId) {
        return ApiResponse.ok(discoveryService.tripEta(tripId, destinationStopId));
    }
}
