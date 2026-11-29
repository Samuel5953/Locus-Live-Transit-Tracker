package com.smartbus.server.booking.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

public record OfflineValidationRequest(
        @NotBlank String qrCode,
        @NotNull UUID tripId,
        Instant verifiedAt,
        String deviceId) {
}
