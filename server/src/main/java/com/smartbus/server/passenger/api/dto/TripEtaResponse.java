package com.smartbus.server.passenger.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TripEtaResponse(
        UUID tripId,
        UUID routeId,
        String routeCode,
        UUID destinationStopId,
        String destinationStopName,
        String gpsStatus,
        Instant scheduledArrival,
        Instant estimatedArrival,
        Long delaySeconds,
        BigDecimal distanceRemainingKm,
        BigDecimal traveledDistanceKm,
        BigDecimal effectiveSpeedKmh,
        String confidence,
        boolean etaAvailable,
        Instant generatedAt) {
}
