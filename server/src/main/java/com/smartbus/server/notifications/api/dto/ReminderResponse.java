package com.smartbus.server.notifications.api.dto;

import java.time.Instant;
import java.util.UUID;

public record ReminderResponse(
        UUID id,
        UUID tripId,
        UUID stopId,
        String stopName,
        int minutesBefore,
        String status,
        Instant estimatedArrival,
        boolean etaAvailable,
        Instant createdAt) {
}
