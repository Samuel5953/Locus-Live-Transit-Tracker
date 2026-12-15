package com.smartbus.server.tracking.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.tracking.api.dto.DriverGrievanceResponse;
import com.smartbus.server.tracking.api.dto.DriverGrievanceStatusRequest;
import com.smartbus.server.tracking.api.dto.DriverLeaveDecisionRequest;
import com.smartbus.server.tracking.api.dto.DriverLeaveResponse;
import com.smartbus.server.tracking.application.DriverPortalRequestService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/operator")
@PreAuthorize("hasRole('OPERATOR')")
public class OperatorDriverRequestController {

    private final DriverPortalRequestService portalRequestService;

    public OperatorDriverRequestController(DriverPortalRequestService portalRequestService) {
        this.portalRequestService = portalRequestService;
    }

    @GetMapping("/leaves")
    public ApiResponse<List<DriverLeaveResponse>> listLeaves(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(portalRequestService.listOperatorLeaves(userId(principal)));
    }

    @PostMapping("/leaves/{id}/decision")
    public ApiResponse<DriverLeaveResponse> decideLeave(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody DriverLeaveDecisionRequest request) {
        return ApiResponse.ok(
                portalRequestService.decideLeave(userId(principal), id, request),
                "Leave request updated");
    }

    @GetMapping("/grievances")
    public ApiResponse<List<DriverGrievanceResponse>> listGrievances(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(portalRequestService.listOperatorGrievances(userId(principal)));
    }

    @PostMapping("/grievances/{id}/status")
    public ApiResponse<DriverGrievanceResponse> updateGrievanceStatus(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody DriverGrievanceStatusRequest request) {
        return ApiResponse.ok(
                portalRequestService.updateGrievanceStatus(userId(principal), id, request),
                "Grievance updated");
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
