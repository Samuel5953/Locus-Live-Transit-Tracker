package com.smartbus.server.payments.api.dto;

import jakarta.validation.constraints.NotBlank;

public record PaymentWebhookRequest(
        @NotBlank String intentId,
        @NotBlank String status,
        String failureReason) {
}
