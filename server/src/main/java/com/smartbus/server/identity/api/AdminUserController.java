package com.smartbus.server.identity.api;

import com.smartbus.common.web.ApiResponse;
import com.smartbus.server.identity.api.dto.AdminUsersOverviewResponse;
import com.smartbus.server.identity.application.AdminUserDirectoryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

    private final AdminUserDirectoryService directoryService;

    public AdminUserController(AdminUserDirectoryService directoryService) {
        this.directoryService = directoryService;
    }

    @GetMapping
    public ApiResponse<AdminUsersOverviewResponse> list() {
        return ApiResponse.ok(directoryService.directory());
    }
}
