package com.smartbus.server.passenger.api.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record RouteStopDetailResponse(
        UUID stopId,
        String code,
        String name,
        String address,
        BigDecimal latitude,
        BigDecimal longitude,
        int stopSequence,
        BigDecimal distanceFromOriginKm,
        int dwellSeconds) {
}
