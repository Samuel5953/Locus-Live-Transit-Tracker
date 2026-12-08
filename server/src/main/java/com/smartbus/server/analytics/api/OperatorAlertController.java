package com.smartbus.server.analytics.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.analytics.api.dto.TripAlertResponse;
import com.smartbus.server.analytics.application.FleetAnomalyService;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/operator/alerts")
@PreAuthorize("hasRole('OPERATOR')")
public class OperatorAlertController {

    private final FleetAnomalyService fleetAnomalyService;

    public OperatorAlertController(FleetAnomalyService fleetAnomalyService) {
        this.fleetAnomalyService = fleetAnomalyService;
    }

    @GetMapping
    public ApiResponse<List<TripAlertResponse>> list(
            @AuthenticationPrincipal UserDetails principal,
            @RequestParam(name = "status", required = false) String status) {
        return ApiResponse.ok(fleetAnomalyService.listForOperator(userId(principal), status));
    }

    @PostMapping("/{alertId}/resolve")
    public ApiResponse<TripAlertResponse> resolve(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID alertId) {
        return ApiResponse.ok(fleetAnomalyService.resolve(userId(principal), alertId), "Alert resolved");
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
