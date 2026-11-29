package com.smartbus.server.booking.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.booking.api.dto.OfflineSyncRequest;
import com.smartbus.server.booking.api.dto.OfflineSyncResponse;
import com.smartbus.server.booking.api.dto.PublicKeyResponse;
import com.smartbus.server.booking.api.dto.VerifyTicketRequest;
import com.smartbus.server.booking.api.dto.VerifyTicketResponse;
import com.smartbus.server.booking.application.TicketVerificationService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController("driverTicketController")
@RequestMapping("/api/v1/driver/tickets")
@PreAuthorize("hasRole('DRIVER')")
public class DriverTicketController {

    private final TicketVerificationService verificationService;

    public DriverTicketController(TicketVerificationService verificationService) {
        this.verificationService = verificationService;
    }

    @PostMapping("/verify")
    public ApiResponse<VerifyTicketResponse> verify(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody VerifyTicketRequest request) {
        VerifyTicketResponse response = verificationService.verifyOnline(userId(principal), request);
        return ApiResponse.ok(response, response.message());
    }

    @PostMapping("/verify/offline-sync")
    public ApiResponse<OfflineSyncResponse> offlineSync(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody OfflineSyncRequest request) {
        return ApiResponse.ok(verificationService.syncOffline(userId(principal), request), "Offline tickets synced");
    }

    @GetMapping("/public-key")
    public ApiResponse<PublicKeyResponse> publicKey() {
        return ApiResponse.ok(verificationService.publicKey());
    }

    private UUID userId(UserDetails principal) {
        return UUID.fromString(principal.getUsername());
    }
}
