package com.smartbus.server.identity.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.identity.api.dto.AuthResponse;
import com.smartbus.server.identity.api.dto.ChangePasswordRequest;
import com.smartbus.server.identity.api.dto.LoginRequest;
import com.smartbus.server.identity.api.dto.RefreshRequest;
import com.smartbus.server.identity.api.dto.RegisterRequest;
import com.smartbus.server.identity.api.dto.UpdateProfileRequest;
import com.smartbus.server.identity.api.dto.UserResponse;
import com.smartbus.server.identity.api.dto.VerifyPasswordRequest;
import com.smartbus.server.identity.application.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<UserResponse>> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest servletRequest) {
        UserResponse user = authService.register(request, servletRequest.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(user, "Account created"));
    }

    @PostMapping("/login")
    public ApiResponse<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest servletRequest) {
        return ApiResponse.ok(authService.login(request, servletRequest.getRemoteAddr()));
    }

    @PostMapping("/refresh")
    public ApiResponse<AuthResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        return ApiResponse.ok(authService.refresh(request));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@Valid @RequestBody RefreshRequest request) {
        authService.logout(request);
        return ApiResponse.ok(null, "Signed out");
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<UserResponse> me(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.ok(authService.me(UUID.fromString(principal.getUsername())));
    }

    @PatchMapping("/me")
    @PreAuthorize("isAuthenticated() and !hasRole('ADMIN')")
    public ApiResponse<UserResponse> updateMe(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody UpdateProfileRequest request,
            HttpServletRequest servletRequest) {
        UserResponse updated = authService.updateProfile(
                UUID.fromString(principal.getUsername()),
                request,
                servletRequest.getRemoteAddr());
        return ApiResponse.ok(updated, "Profile updated");
    }

    @PostMapping("/verify-password")
    @PreAuthorize("isAuthenticated() and !hasRole('ADMIN')")
    public ApiResponse<Void> verifyPassword(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody VerifyPasswordRequest request) {
        authService.verifyPassword(UUID.fromString(principal.getUsername()), request);
        return ApiResponse.ok(null, "Password verified");
    }

    @PostMapping("/change-password")
    @PreAuthorize("isAuthenticated() and !hasRole('ADMIN')")
    public ApiResponse<Void> changePassword(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody ChangePasswordRequest request,
            HttpServletRequest servletRequest) {
        authService.changePassword(
                UUID.fromString(principal.getUsername()),
                request,
                servletRequest.getRemoteAddr());
        return ApiResponse.ok(null, "Password updated");
    }
}
