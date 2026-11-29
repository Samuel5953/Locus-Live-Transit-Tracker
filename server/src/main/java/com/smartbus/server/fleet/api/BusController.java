package com.smartbus.server.fleet.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.fleet.api.dto.BusRequest;
import com.smartbus.server.fleet.api.dto.BusResponse;
import com.smartbus.server.fleet.application.BusService;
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
@RequestMapping("/api/v1/operator/buses")
@PreAuthorize("hasRole('OPERATOR')")
public class BusController {

    private final BusService busService;

    public BusController(BusService busService) {
        this.busService = busService;
    }

    @GetMapping
    public ApiResponse<List<BusResponse>> list(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(busService.list(userId(principal)));
    }

    @GetMapping("/{id}")
    public ApiResponse<BusResponse> get(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        return ApiResponse.ok(busService.get(userId(principal), id));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<BusResponse>> create(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody BusRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(busService.create(userId(principal), request), "Bus created"));
    }

    @PutMapping("/{id}")
    public ApiResponse<BusResponse> update(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody BusRequest request) {
        return ApiResponse.ok(busService.update(userId(principal), id, request), "Bus updated");
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deactivate(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        busService.deactivate(userId(principal), id);
        return ApiResponse.ok(null, "Bus deactivated");
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
