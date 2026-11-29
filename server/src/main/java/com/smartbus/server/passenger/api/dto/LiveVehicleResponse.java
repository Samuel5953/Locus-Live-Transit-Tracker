package com.smartbus.server.passenger.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record LiveVehicleResponse(
        UUID tripId,
        String busRegistration,
        String status,
        String gpsStatus,
        BigDecimal latitude,
        BigDecimal longitude,
        BigDecimal speedKmh,
        Instant recordedAt) {
}
