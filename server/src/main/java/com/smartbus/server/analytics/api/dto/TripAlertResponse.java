package com.smartbus.server.analytics.api.dto;

import java.time.Instant;
import java.util.UUID;

public record TripAlertResponse(
        UUID id,
        UUID tripId,
        UUID operatorId,
        String type,
        String severity,
        String status,
        String detail,
        Instant detectedAt,
        Instant lastSeenAt,
        Instant resolvedAt) {
}
