package com.smartbus.server.identity.api.dto;

import com.smartbus.common.domain.Role;
import java.util.UUID;

public record UserResponse(
        UUID id,
        String email,
        String fullName,
        String phone,
        Role role,
        String status,
        boolean emailVerified) {
}
