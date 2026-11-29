package com.smartbus.server.fleet.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.fleet.api.dto.BusStopRequest;
import com.smartbus.server.fleet.api.dto.BusStopResponse;
import com.smartbus.server.fleet.application.BusStopService;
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
@RequestMapping("/api/v1/operator/stops")
@PreAuthorize("hasRole('OPERATOR')")
public class BusStopController {

    private final BusStopService busStopService;

    public BusStopController(BusStopService busStopService) {
        this.busStopService = busStopService;
    }

    @GetMapping
    public ApiResponse<List<BusStopResponse>> list(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(busStopService.list(userId(principal)));
    }

    @GetMapping("/{id}")
    public ApiResponse<BusStopResponse> get(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        return ApiResponse.ok(busStopService.get(userId(principal), id));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<BusStopResponse>> create(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody BusStopRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(busStopService.create(userId(principal), request), "Stop created"));
    }

    @PutMapping("/{id}")
    public ApiResponse<BusStopResponse> update(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody BusStopRequest request) {
        return ApiResponse.ok(busStopService.update(userId(principal), id, request), "Stop updated");
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deactivate(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        busStopService.deactivate(userId(principal), id);
        return ApiResponse.ok(null, "Stop deactivated");
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
