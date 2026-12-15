package com.smartbus.server.fleet.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.fleet.api.dto.SeatResponse;
import com.smartbus.server.fleet.api.dto.TripRequest;
import com.smartbus.server.fleet.api.dto.TripResponse;
import com.smartbus.server.fleet.api.dto.TripUpdateRequest;
import com.smartbus.server.fleet.application.TripService;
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
@RequestMapping("/api/v1/operator/trips")
@PreAuthorize("hasRole('OPERATOR')")
public class TripController {

    private final TripService tripService;

    public TripController(TripService tripService) {
        this.tripService = tripService;
    }

    @GetMapping
    public ApiResponse<List<TripResponse>> list(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(tripService.list(userId(principal)));
    }

    @GetMapping("/{id}")
    public ApiResponse<TripResponse> get(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        return ApiResponse.ok(tripService.get(userId(principal), id));
    }

    @GetMapping("/{id}/seats")
    public ApiResponse<List<SeatResponse>> seats(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        return ApiResponse.ok(tripService.seats(userId(principal), id));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<TripResponse>> create(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody TripRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(tripService.create(userId(principal), request), "Trip created"));
    }

    @PutMapping("/{id}")
    public ApiResponse<TripResponse> update(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody TripUpdateRequest request) {
        return ApiResponse.ok(tripService.update(userId(principal), id, request), "Trip updated");
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<TripResponse> cancel(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        return ApiResponse.ok(tripService.cancel(userId(principal), id), "Trip cancelled");
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        tripService.delete(userId(principal), id);
        return ApiResponse.ok(null, "Trip deleted");
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
