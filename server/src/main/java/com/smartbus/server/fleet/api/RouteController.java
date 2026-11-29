package com.smartbus.server.fleet.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.fleet.api.dto.RouteRequest;
import com.smartbus.server.fleet.api.dto.RouteResponse;
import com.smartbus.server.fleet.application.RouteService;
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
@RequestMapping("/api/v1/operator/routes")
@PreAuthorize("hasRole('OPERATOR')")
public class RouteController {

    private final RouteService routeService;

    public RouteController(RouteService routeService) {
        this.routeService = routeService;
    }

    @GetMapping
    public ApiResponse<List<RouteResponse>> list(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(routeService.list(userId(principal)));
    }

    @GetMapping("/{id}")
    public ApiResponse<RouteResponse> get(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        return ApiResponse.ok(routeService.get(userId(principal), id));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<RouteResponse>> create(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody RouteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(routeService.create(userId(principal), request), "Route created"));
    }

    @PutMapping("/{id}")
    public ApiResponse<RouteResponse> update(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody RouteRequest request) {
        return ApiResponse.ok(routeService.update(userId(principal), id, request), "Route updated");
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deactivate(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        routeService.deactivate(userId(principal), id);
        return ApiResponse.ok(null, "Route deactivated");
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
