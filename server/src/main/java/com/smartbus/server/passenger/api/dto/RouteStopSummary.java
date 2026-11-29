package com.smartbus.server.passenger.api.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record RouteStopSummary(
        UUID stopId,
        String code,
        String name,
        BigDecimal latitude,
        BigDecimal longitude,
        int stopSequence,
        BigDecimal distanceFromOriginKm) {
}
