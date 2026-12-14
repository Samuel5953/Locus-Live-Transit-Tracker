package com.smartbus.server.identity.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.identity.api.dto.AdminUsersOverviewResponse;
import com.smartbus.server.identity.application.AdminRemovalService;
import com.smartbus.server.identity.application.AdminUserDirectoryService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

    private final AdminUserDirectoryService directoryService;
    private final AdminRemovalService removalService;

    public AdminUserController(
            AdminUserDirectoryService directoryService,
            AdminRemovalService removalService) {
        this.directoryService = directoryService;
        this.removalService = removalService;
    }

    @GetMapping("/users")
    public ApiResponse<AdminUsersOverviewResponse> list() {
        return ApiResponse.ok(directoryService.directory());
    }

    @DeleteMapping("/users/{id}")
    public ApiResponse<Void> removeUser(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserDetails principal,
            HttpServletRequest servletRequest) {
        removalService.removeUser(id, UUID.fromString(principal.getUsername()), servletRequest.getRemoteAddr());
        return ApiResponse.ok(null, "User removed");
    }

    @DeleteMapping("/operators/{id}")
    public ApiResponse<Void> removeOperator(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserDetails principal,
            HttpServletRequest servletRequest) {
        removalService.removeOperator(id, UUID.fromString(principal.getUsername()), servletRequest.getRemoteAddr());
        return ApiResponse.ok(null, "Operator removed");
    }

    @DeleteMapping("/buses/{id}")
    public ApiResponse<Void> removeBus(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserDetails principal,
            HttpServletRequest servletRequest) {
        removalService.removeBus(id, UUID.fromString(principal.getUsername()), servletRequest.getRemoteAddr());
        return ApiResponse.ok(null, "Bus removed");
    }
}
