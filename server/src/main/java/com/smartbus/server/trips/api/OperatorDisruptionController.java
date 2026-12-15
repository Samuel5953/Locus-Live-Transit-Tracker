package com.smartbus.server.trips.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.trips.api.dto.DisruptionRequest;
import com.smartbus.server.trips.api.dto.DisruptionResponse;
import com.smartbus.server.trips.application.DisruptionService;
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
@RequestMapping("/api/v1/operator/disruptions")
@PreAuthorize("hasRole('OPERATOR')")
public class OperatorDisruptionController {

    private final DisruptionService disruptionService;

    public OperatorDisruptionController(DisruptionService disruptionService) {
        this.disruptionService = disruptionService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<DisruptionResponse>> create(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody DisruptionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(disruptionService.create(userId(principal), request), "Disruption reported"));
    }

    @GetMapping
    public ApiResponse<List<DisruptionResponse>> list(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(disruptionService.listForOperator(userId(principal)));
    }

    @PutMapping("/{disruptionId}")
    public ApiResponse<DisruptionResponse> update(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID disruptionId,
            @Valid @RequestBody DisruptionRequest request) {
        return ApiResponse.ok(
                disruptionService.update(userId(principal), disruptionId, request),
                "Disruption updated");
    }

    @PostMapping("/{disruptionId}/resolve")
    public ApiResponse<DisruptionResponse> resolve(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID disruptionId) {
        return ApiResponse.ok(disruptionService.resolve(userId(principal), disruptionId), "Disruption resolved");
    }

    @DeleteMapping("/{disruptionId}")
    public ApiResponse<Void> delete(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID disruptionId) {
        disruptionService.delete(userId(principal), disruptionId);
        return ApiResponse.ok(null, "Disruption deleted");
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
