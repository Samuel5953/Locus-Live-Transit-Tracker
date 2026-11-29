package com.smartbus.server.payments.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CheckoutResponse(
        UUID paymentId,
        UUID bookingId,
        String provider,
        String intentId,
        BigDecimal amount,
        String currency,
        String status,
        Instant bookingExpiresAt) {
}
