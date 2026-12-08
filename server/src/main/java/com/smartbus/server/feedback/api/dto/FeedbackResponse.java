package com.smartbus.server.feedback.api.dto;

import java.time.Instant;
import java.util.UUID;

public record FeedbackResponse(
        UUID id,
        UUID userId,
        UUID tripId,
        UUID busId,
        int rating,
        String comment,
        String status,
        Instant createdAt) {
}
