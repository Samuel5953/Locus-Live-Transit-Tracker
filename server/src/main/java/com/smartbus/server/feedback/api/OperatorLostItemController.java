package com.smartbus.server.feedback.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.feedback.api.dto.LostItemResponse;
import com.smartbus.server.feedback.api.dto.LostItemStatusRequest;
import com.smartbus.server.feedback.application.LostItemService;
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
@RequestMapping("/api/v1/operator/lost-items")
@PreAuthorize("hasRole('OPERATOR')")
public class OperatorLostItemController {

    private final LostItemService lostItemService;

    public OperatorLostItemController(LostItemService lostItemService) {
        this.lostItemService = lostItemService;
    }

    @GetMapping
    public ApiResponse<List<LostItemResponse>> list(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(lostItemService.listForOperator(userId(principal)));
    }

    @PostMapping("/{itemId}/status")
    public ApiResponse<LostItemResponse> status(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID itemId,
            @Valid @RequestBody LostItemStatusRequest request) {
        return ApiResponse.ok(
                lostItemService.updateStatus(userId(principal), itemId, request.status()),
                "Lost item status updated");
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
