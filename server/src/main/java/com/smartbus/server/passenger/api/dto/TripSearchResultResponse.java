package com.smartbus.server.passenger.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record TripSearchResultResponse(
        UUID tripId,
        UUID routeId,
        String routeCode,
        String routeName,
        String operatorName,
        String busRegistration,
        LocalDate serviceDate,
        String status,
        String gpsStatus,
        BigDecimal fareAmount,
        String currency,
        long availableSeats,
        boolean hasReservedSeats,
        RouteStopSummary origin,
        RouteStopSummary destination,
        BigDecimal distanceKm,
        Instant scheduledDepartureAtOrigin,
        Instant scheduledArrivalAtDestination,
        Instant estimatedDepartureAtOrigin,
        Instant estimatedArrivalAtDestination,
        Long delaySeconds,
        boolean etaAvailable,
        String etaConfidence) {
}
