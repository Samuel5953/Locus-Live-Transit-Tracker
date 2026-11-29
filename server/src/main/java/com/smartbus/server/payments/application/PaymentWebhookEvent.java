package com.smartbus.server.payments.application;

public record PaymentWebhookEvent(
        String intentId,
        String status,
        String failureReason) {
}
