package com.smartbus.server.analytics.api.dto;

import java.time.Instant;
import java.util.UUID;

public record OccupancyResponse(
        UUID tripId,
        int capacity,
        long bookedSeats,
        int predictedPassengers,
        double occupancyPercent,
        String level,
        String basis,
        int sampleSize,
        Instant asOf) {
}
