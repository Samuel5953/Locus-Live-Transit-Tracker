package com.smartbus.server.trips.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public record DisruptionRequest(
        UUID tripId,
        UUID routeId,
        @NotBlank @Size(max = 40) String type,
        @Size(max = 20) String severity,
        @Size(max = 2000) String description,
        Instant startsAt,
        Instant endsAt) {
}
