package com.smartbus.server.fleet.api.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record BusStopResponse(
        UUID id,
        String code,
        String name,
        String address,
        BigDecimal latitude,
        BigDecimal longitude,
        boolean active) {
}
