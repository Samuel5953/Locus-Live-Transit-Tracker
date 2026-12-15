package com.smartbus.server.fleet.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.fleet.api.dto.DriverRequest;
import com.smartbus.server.fleet.api.dto.DriverResponse;
import com.smartbus.server.fleet.api.dto.DriverUpdateRequest;
import com.smartbus.server.fleet.application.DriverService;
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
@RequestMapping("/api/v1/operator/drivers")
@PreAuthorize("hasRole('OPERATOR')")
public class DriverController {

    private final DriverService driverService;

    public DriverController(DriverService driverService) {
        this.driverService = driverService;
    }

    @GetMapping
    public ApiResponse<List<DriverResponse>> list(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(driverService.list(userId(principal)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<DriverResponse>> create(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody DriverRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(driverService.create(userId(principal), request), "Driver created"));
    }

    @PutMapping("/{id}")
    public ApiResponse<DriverResponse> update(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody DriverUpdateRequest request) {
        return ApiResponse.ok(driverService.update(userId(principal), id, request), "Driver updated");
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        driverService.delete(userId(principal), id);
        return ApiResponse.ok(null, "Driver deleted");
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
