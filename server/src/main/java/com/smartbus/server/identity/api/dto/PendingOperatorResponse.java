package com.smartbus.server.identity.api.dto;

import java.time.Instant;
import java.util.UUID;

public record PendingOperatorResponse(
        UUID id,
        UUID userId,
        String email,
        String fullName,
        String companyName,
        String registrationNumber,
        String status,
        Instant createdAt) {
}
