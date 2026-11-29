package com.smartbus.server.identity.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.identity.api.dto.UserResponse;
import com.smartbus.server.identity.application.AuthService;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/passenger")
public class PassengerController {

    private final AuthService authService;

    public PassengerController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/profile")
    @PreAuthorize("hasRole('PASSENGER')")
    public ApiResponse<UserResponse> profile(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(authService.me(UUID.fromString(principal.getUsername())));
    }
}
