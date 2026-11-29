package com.smartbus.server.tracking.api.dto;

import java.util.UUID;

public record DriverProfileResponse(
        UUID driverId,
        UUID userId,
        String email,
        String fullName,
        String licenseNumber,
        UUID operatorId,
        String operatorName,
        String status) {
}
