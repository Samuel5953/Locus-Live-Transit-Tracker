package com.smartbus.server.notifications.api.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        UUID tripId,
        String type,
        String title,
        String body,
        Map<String, Object> data,
        String channel,
        Instant readAt,
        Instant createdAt) {
}
