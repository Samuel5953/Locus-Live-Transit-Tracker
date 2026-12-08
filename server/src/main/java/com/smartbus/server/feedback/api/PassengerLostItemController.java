package com.smartbus.server.feedback.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.feedback.api.dto.LostItemRequest;
import com.smartbus.server.feedback.api.dto.LostItemResponse;
import com.smartbus.server.feedback.application.LostItemService;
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

@RestController
@RequestMapping("/api/v1/passenger/lost-items")
@PreAuthorize("isAuthenticated()")
public class PassengerLostItemController {

    private final LostItemService lostItemService;

    public PassengerLostItemController(LostItemService lostItemService) {
        this.lostItemService = lostItemService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<LostItemResponse>> report(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody LostItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(lostItemService.report(userId(principal), request), "Lost item reported"));
    }

    @GetMapping
    public ApiResponse<List<LostItemResponse>> list(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(lostItemService.listMine(userId(principal)));
    }

    @PostMapping("/{itemId}/close")
    public ApiResponse<LostItemResponse> close(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID itemId) {
        return ApiResponse.ok(lostItemService.closeMine(userId(principal), itemId), "Lost item report closed");
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
