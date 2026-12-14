package com.smartbus.server.identity.api.dto;

import java.time.Instant;
import java.util.UUID;

public record OperatorProfileResponse(
        UUID id,
        UUID userId,
        String companyName,
        String registrationNumber,
        String status,
        String rejectionReason,
        Instant verifiedAt,
        Instant createdAt,
        Instant updatedAt) {
}
