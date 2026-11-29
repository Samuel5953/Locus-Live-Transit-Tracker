package com.smartbus.server.identity.api.dto;

import com.smartbus.common.domain.Role;
import java.util.UUID;

public record AuthResponse(
        UUID userId,
        String email,
        Role role,
        String status,
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        long refreshExpiresIn) {
}
