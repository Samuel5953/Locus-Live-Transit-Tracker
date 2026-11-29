package com.smartbus.server.passenger.api.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record StopSummaryResponse(
        UUID id,
        String code,
        String name,
        String address,
        BigDecimal latitude,
        BigDecimal longitude) {
}
