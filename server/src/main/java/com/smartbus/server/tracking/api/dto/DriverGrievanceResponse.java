package com.smartbus.server.tracking.api.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record DriverGrievanceResponse(
        UUID id,
        UUID driverId,
        String driverName,
        String driverEmail,
        UUID tripId,
        String routeCode,
        String routeName,
        LocalDate serviceDate,
        String category,
        String subject,
        String description,
        String status,
        String resolutionNote,
        Instant resolvedAt,
        Instant createdAt) {
}
