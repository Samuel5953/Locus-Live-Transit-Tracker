package com.smartbus.server.payments.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PaymentResponse(
        UUID paymentId,
        UUID bookingId,
        String provider,
        String intentId,
        BigDecimal amount,
        String currency,
        String status,
        String failureReason,
        Instant paidAt,
        Instant createdAt,
        List<RefundResponse> refunds) {
}
