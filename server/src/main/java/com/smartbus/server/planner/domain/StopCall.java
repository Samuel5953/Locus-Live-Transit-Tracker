package com.smartbus.server.planner.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record StopCall(
        UUID stopId,
        String stopCode,
        String stopName,
        int sequence,
        BigDecimal distanceFromOriginKm,
        Instant arrivalAt,
        Instant departureAt) {
}
