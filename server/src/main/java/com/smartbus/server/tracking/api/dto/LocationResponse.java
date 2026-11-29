package com.smartbus.server.tracking.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record LocationResponse(
        UUID tripId,
        BigDecimal latitude,
        BigDecimal longitude,
        BigDecimal speedKmh,
        BigDecimal headingDeg,
        BigDecimal accuracyM,
        Instant recordedAt,
        Instant receivedAt,
        String gpsStatus,
        String source) {
}
