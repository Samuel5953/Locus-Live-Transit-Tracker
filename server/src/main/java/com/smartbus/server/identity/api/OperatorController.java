package com.smartbus.server.identity.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.identity.api.dto.OperatorProfileResponse;
import com.smartbus.server.identity.application.OperatorApprovalService;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/operator")
public class OperatorController {

    private final OperatorApprovalService approvalService;

    public OperatorController(OperatorApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    @GetMapping("/profile")
    @PreAuthorize("hasRole('OPERATOR')")
    public ApiResponse<OperatorProfileResponse> profile(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(approvalService.profile(UUID.fromString(principal.getUsername())));
    }
}
