package com.smartbus.server.planner.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record JourneyLegResponse(
        UUID tripId,
        UUID routeId,
        String routeCode,
        String routeName,
        String operatorName,
        String busRegistration,
        UUID originStopId,
        String originStopCode,
        String originStopName,
        UUID destinationStopId,
        String destinationStopCode,
        String destinationStopName,
        Instant departureAt,
        Instant arrivalAt,
        BigDecimal fareAmount,
        String currency,
        long availableSeats) {
}
