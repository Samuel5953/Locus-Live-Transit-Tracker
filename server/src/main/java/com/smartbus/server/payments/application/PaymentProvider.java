package com.smartbus.server.payments.application;

import java.math.BigDecimal;
import java.util.UUID;

public interface PaymentProvider {

    String code();

    String createIntent(UUID bookingId, BigDecimal amount, String currency);

    String refund(String intentId, BigDecimal amount, String currency);

    boolean verifyWebhook(String payload, String signature);

    PaymentWebhookEvent parseWebhook(String payload);
}
