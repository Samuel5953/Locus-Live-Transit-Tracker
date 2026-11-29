package com.smartbus.server.tracking.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record LiveTripResponse(
        UUID tripId,
        UUID operatorId,
        UUID routeId,
        String routeCode,
        String routeName,
        UUID busId,
        String busRegistration,
        UUID driverId,
        String driverName,
        String status,
        String gpsStatus,
        BigDecimal latitude,
        BigDecimal longitude,
        BigDecimal speedKmh,
        BigDecimal headingDeg,
        BigDecimal accuracyM,
        String source,
        Instant recordedAt,
        Instant lastLocationAt,
        Instant plannedDeparture,
        Instant plannedArrival,
        long staleAfterSeconds) {
}
