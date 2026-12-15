package com.smartbus.server.tracking.api.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record DriverLeaveResponse(
        UUID id,
        UUID driverId,
        String driverName,
        String driverEmail,
        String licenseNumber,
        LocalDate startDate,
        LocalDate endDate,
        String reason,
        String status,
        String operatorNote,
        Instant reviewedAt,
        Instant createdAt) {
}
