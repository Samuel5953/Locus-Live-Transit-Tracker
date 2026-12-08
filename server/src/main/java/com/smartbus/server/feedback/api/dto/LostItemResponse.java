package com.smartbus.server.feedback.api.dto;

import java.time.Instant;
import java.util.UUID;

public record LostItemResponse(
        UUID id,
        UUID reporterId,
        UUID tripId,
        UUID stopId,
        String itemName,
        String description,
        String contactPhone,
        String status,
        Instant reportedAt,
        Instant resolvedAt) {
}
