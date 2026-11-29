package com.smartbus.server.trips.api.dto;

import java.time.Instant;
import java.util.UUID;

public record DisruptionResponse(
        UUID id,
        UUID operatorId,
        UUID tripId,
        UUID routeId,
        String type,
        String severity,
        String description,
        Instant startsAt,
        Instant endsAt,
        boolean active,
        Instant createdAt) {
}
