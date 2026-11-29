package com.smartbus.server.trips.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.trips.api.dto.DisruptionResponse;
import com.smartbus.server.trips.application.DisruptionService;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/passenger/disruptions")
@PreAuthorize("isAuthenticated()")
public class PassengerDisruptionController {

    private final DisruptionService disruptionService;

    public PassengerDisruptionController(DisruptionService disruptionService) {
        this.disruptionService = disruptionService;
    }

    @GetMapping
    public ApiResponse<List<DisruptionResponse>> active(
            @RequestParam(name = "routeId", required = false) UUID routeId,
            @RequestParam(name = "tripId", required = false) UUID tripId) {
        return ApiResponse.ok(disruptionService.listActive(routeId, tripId));
    }
}
