package com.smartbus.server.identity.api.dto;

import com.smartbus.common.domain.Role;
import java.time.Instant;
import java.util.UUID;

public record AdminUserSummaryResponse(
        UUID id,
        String email,
        String fullName,
        String phone,
        Role role,
        String status,
        boolean emailVerified,
        Instant lastLoginAt,
        Instant createdAt,
        UUID operatorId,
        String companyName,
        String registrationNumber,
        String operatorStatus,
        String rejectionReason,
        long bookingCount,
        long busCount) {
}
