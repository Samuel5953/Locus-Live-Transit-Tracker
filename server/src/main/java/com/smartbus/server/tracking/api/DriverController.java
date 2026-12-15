package com.smartbus.server.tracking.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.tracking.api.dto.DriverGrievanceRequest;
import com.smartbus.server.tracking.api.dto.DriverGrievanceResponse;
import com.smartbus.server.tracking.api.dto.DriverLeaveRequestDto;
import com.smartbus.server.tracking.api.dto.DriverLeaveResponse;
import com.smartbus.server.tracking.api.dto.DriverProfileResponse;
import com.smartbus.server.tracking.api.dto.DriverTripResponse;
import com.smartbus.server.tracking.api.dto.LocationRequest;
import com.smartbus.server.tracking.api.dto.LocationResponse;
import com.smartbus.server.tracking.application.DriverPortalRequestService;
import com.smartbus.server.tracking.application.DriverTripService;
import com.smartbus.server.tracking.application.TrackingService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController("driverTrackingController")
@RequestMapping("/api/v1/driver")
@PreAuthorize("hasRole('DRIVER')")
public class DriverController {

    private final DriverTripService driverTripService;
    private final TrackingService trackingService;
    private final DriverPortalRequestService portalRequestService;

    public DriverController(
            DriverTripService driverTripService,
            TrackingService trackingService,
            DriverPortalRequestService portalRequestService) {
        this.driverTripService = driverTripService;
        this.trackingService = trackingService;
        this.portalRequestService = portalRequestService;
    }

    @GetMapping("/profile")
    public ApiResponse<DriverProfileResponse> profile(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(driverTripService.profile(userId(principal)));
    }

    @GetMapping("/trips")
    public ApiResponse<List<DriverTripResponse>> trips(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(driverTripService.trips(userId(principal)));
    }

    @GetMapping("/trips/{id}")
    public ApiResponse<DriverTripResponse> trip(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        return ApiResponse.ok(driverTripService.trip(userId(principal), id));
    }

    @PostMapping("/trips/{id}/start")
    public ApiResponse<DriverTripResponse> start(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        return ApiResponse.ok(driverTripService.start(userId(principal), id), "Trip started");
    }

    @PostMapping("/trips/{id}/complete")
    public ApiResponse<DriverTripResponse> complete(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        return ApiResponse.ok(driverTripService.complete(userId(principal), id), "Trip completed");
    }

    @PostMapping("/trips/{id}/location")
    public ResponseEntity<ApiResponse<LocationResponse>> location(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody LocationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(trackingService.ingest(userId(principal), id, request), "Location recorded"));
    }

    @GetMapping("/trips/{id}/locations")
    public ApiResponse<List<LocationResponse>> locations(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        return ApiResponse.ok(trackingService.history(userId(principal), id));
    }

    @GetMapping("/leaves")
    public ApiResponse<List<DriverLeaveResponse>> leaves(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(portalRequestService.listDriverLeaves(userId(principal)));
    }

    @PostMapping("/leaves")
    public ResponseEntity<ApiResponse<DriverLeaveResponse>> requestLeave(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody DriverLeaveRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(portalRequestService.requestLeave(userId(principal), request), "Leave request submitted"));
    }

    @PostMapping("/leaves/{id}/cancel")
    public ApiResponse<DriverLeaveResponse> cancelLeave(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        return ApiResponse.ok(portalRequestService.cancelDriverLeave(userId(principal), id), "Leave request cancelled");
    }

    @GetMapping("/grievances")
    public ApiResponse<List<DriverGrievanceResponse>> grievances(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(portalRequestService.listDriverGrievances(userId(principal)));
    }

    @PostMapping("/grievances")
    public ResponseEntity<ApiResponse<DriverGrievanceResponse>> submitGrievance(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody DriverGrievanceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(portalRequestService.submitGrievance(userId(principal), request), "Grievance submitted"));
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
