package com.smartbus.server.booking.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record VerifyTicketRequest(
        @NotBlank String qrCode,
        @NotNull UUID tripId,
        String deviceId) {
}
