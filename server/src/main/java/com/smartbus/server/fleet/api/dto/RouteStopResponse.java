package com.smartbus.server.fleet.api.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record RouteStopResponse(
        UUID stopId,
        String code,
        String name,
        int stopSequence,
        BigDecimal distanceFromOriginKm,
        int dwellSeconds) {
}
