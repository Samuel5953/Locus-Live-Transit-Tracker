package com.smartbus.server.payments.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "payments.provider", havingValue = "SANDBOX", matchIfMissing = true)
public class SandboxPaymentProvider implements PaymentProvider {

    private final ObjectMapper objectMapper;
    private final String webhookSecret;
    private final long toleranceSeconds;

    public SandboxPaymentProvider(
            ObjectMapper objectMapper,
            @Value("${payments.sandbox.webhook-secret:local-sandbox-webhook-secret}") String webhookSecret,
            @Value("${payments.webhook-tolerance-seconds:300}") long toleranceSeconds) {
        this.objectMapper = objectMapper;
        this.webhookSecret = webhookSecret;
        this.toleranceSeconds = toleranceSeconds;
    }

    @Override
    public String code() {
        return "SANDBOX";
    }

    @Override
    public String createIntent(UUID bookingId, BigDecimal amount, String currency) {
        return "sbx_" + UUID.randomUUID().toString().replace("-", "");
    }

    @Override
    public String refund(String intentId, BigDecimal amount, String currency) {
        return "sbr_" + UUID.randomUUID().toString().replace("-", "");
    }

    @Override
    public boolean verifyWebhook(String payload, String signature) {
        return WebhookSignature.verify(webhookSecret, payload, signature, toleranceSeconds);
    }

    @Override
    public PaymentWebhookEvent parseWebhook(String payload) {
        try {
            JsonNode root = objectMapper.readTree(payload);
            String intentId = root.path("intentId").asText(null);
            String status = root.path("status").asText(null);
            String failureReason = root.path("failureReason").asText(null);
            if (intentId == null || status == null) {
                throw new IllegalArgumentException("Webhook is missing intentId or status");
            }
            return new PaymentWebhookEvent(intentId, status, failureReason);
        } catch (Exception exception) {
            throw new IllegalArgumentException("Malformed sandbox webhook", exception);
        }
    }

    public String sign(String payload) {
        return WebhookSignature.sign(webhookSecret, payload, Instant.now().getEpochSecond());
    }
}
