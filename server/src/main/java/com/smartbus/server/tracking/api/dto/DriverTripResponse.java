package com.smartbus.server.tracking.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record DriverTripResponse(
        UUID id,
        UUID scheduleId,
        UUID routeId,
        String routeCode,
        String routeName,
        UUID busId,
        String busRegistration,
        UUID driverId,
        LocalDate serviceDate,
        Instant plannedDeparture,
        Instant plannedArrival,
        Instant actualDeparture,
        Instant actualArrival,
        String status,
        String gpsStatus,
        BigDecimal currentLatitude,
        BigDecimal currentLongitude,
        Instant lastLocationAt,
        long seatCount) {
}
