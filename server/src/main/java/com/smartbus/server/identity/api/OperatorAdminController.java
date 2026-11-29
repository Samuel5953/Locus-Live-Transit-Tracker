package com.smartbus.server.identity.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.identity.api.dto.OperatorDecisionRequest;
import com.smartbus.server.identity.api.dto.PendingOperatorResponse;
import com.smartbus.server.identity.application.OperatorApprovalService;
import jakarta.servlet.http.HttpServletRequest;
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
@RequestMapping("/api/v1/admin/operators")
@PreAuthorize("hasRole('ADMIN')")
public class OperatorAdminController {

    private final OperatorApprovalService approvalService;

    public OperatorAdminController(OperatorApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    @GetMapping("/pending")
    public ApiResponse<List<PendingOperatorResponse>> pending() {
        return ApiResponse.ok(approvalService.listPending());
    }

    @PostMapping("/{id}/approve")
    public ApiResponse<PendingOperatorResponse> approve(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserDetails principal,
            HttpServletRequest servletRequest) {
        UUID adminId = UUID.fromString(principal.getUsername());
        return ApiResponse.ok(approvalService.approve(id, adminId, servletRequest.getRemoteAddr()), "Operator approved");
    }

    @PostMapping("/{id}/reject")
    public ApiResponse<Void> reject(
            @PathVariable UUID id,
            @RequestBody OperatorDecisionRequest request,
            @AuthenticationPrincipal UserDetails principal,
            HttpServletRequest servletRequest) {
        UUID adminId = UUID.fromString(principal.getUsername());
        approvalService.reject(id, adminId, request, servletRequest.getRemoteAddr());
        return ApiResponse.ok(null, "Operator rejected");
    }
}
