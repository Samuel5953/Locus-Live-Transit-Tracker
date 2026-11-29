package com.smartbus.server.payments.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record RefundResponse(
        UUID refundId,
        BigDecimal amount,
        String status,
        String providerRefundId,
        String reason,
        Instant processedAt) {
}
