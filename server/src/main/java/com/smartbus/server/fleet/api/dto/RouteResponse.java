package com.smartbus.server.fleet.api.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record RouteResponse(
        UUID id,
        String code,
        String name,
        UUID originStopId,
        UUID destinationStopId,
        BigDecimal distanceKm,
        boolean active,
        List<RouteStopResponse> stops) {
}
