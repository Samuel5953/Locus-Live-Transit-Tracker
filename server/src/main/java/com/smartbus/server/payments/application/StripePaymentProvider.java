package com.smartbus.server.payments.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
@ConditionalOnProperty(name = "payments.provider", havingValue = "STRIPE")
public class StripePaymentProvider implements PaymentProvider {

    private final RestClient client;
    private final ObjectMapper objectMapper;
    private final String webhookSecret;
    private final long toleranceSeconds;

    public StripePaymentProvider(
            ObjectMapper objectMapper,
            @Value("${payments.stripe.api-key:}") String apiKey,
            @Value("${payments.stripe.webhook-secret:}") String webhookSecret,
            @Value("${payments.webhook-tolerance-seconds:300}") long toleranceSeconds) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("payments.stripe.api-key is required when payments.provider=STRIPE");
        }
        if (webhookSecret == null || webhookSecret.isBlank()) {
            throw new IllegalStateException("payments.stripe.webhook-secret is required when payments.provider=STRIPE");
        }
        this.objectMapper = objectMapper;
        this.webhookSecret = webhookSecret;
        this.toleranceSeconds = toleranceSeconds;
        String credentials = Base64.getEncoder()
                .encodeToString((apiKey + ":").getBytes(StandardCharsets.UTF_8));
        this.client = RestClient.builder()
                .baseUrl("https://api.stripe.com")
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Basic " + credentials)
                .build();
    }

    @Override
    public String code() {
        return "STRIPE";
    }

    @Override
    public String createIntent(UUID bookingId, BigDecimal amount, String currency) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("amount", cents(amount));
        form.add("currency", currency.toLowerCase());
        form.add("metadata[bookingId]", bookingId.toString());
        form.add("automatic_payment_methods[enabled]", "true");
        return requestId("/v1/payment_intents", form, "Stripe payment intent failed");
    }

    @Override
    public String refund(String intentId, BigDecimal amount, String currency) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("payment_intent", intentId);
        form.add("amount", cents(amount));
        return requestId("/v1/refunds", form, "Stripe refund failed",
                "refund-" + intentId + "-" + cents(amount));
    }

    @Override
    public boolean verifyWebhook(String payload, String signature) {
        return WebhookSignature.verify(webhookSecret, payload, signature, toleranceSeconds);
    }

    @Override
    public PaymentWebhookEvent parseWebhook(String payload) {
        try {
            JsonNode root = objectMapper.readTree(payload);
            String type = root.path("type").asText("");
            JsonNode object = root.path("data").path("object");
            String intentId = object.path("id").asText(null);
            if (intentId == null) {
                throw new IllegalArgumentException("Stripe webhook is missing the payment intent id");
            }
            return switch (type) {
                case "payment_intent.succeeded" ->
                        new PaymentWebhookEvent(intentId, "SUCCEEDED", null);
                case "payment_intent.payment_failed" -> new PaymentWebhookEvent(
                        intentId,
                        "FAILED",
                        object.path("last_payment_error").path("message").asText(null));
                default -> new PaymentWebhookEvent(intentId, "IGNORED", null);
            };
        } catch (Exception exception) {
            throw new IllegalArgumentException("Malformed Stripe webhook", exception);
        }
    }

    private String requestId(String path, MultiValueMap<String, String> form, String failureMessage) {
        return requestId(path, form, failureMessage, null);
    }

    private String requestId(
            String path,
            MultiValueMap<String, String> form,
            String failureMessage,
            String idempotencyKey) {
        try {
            JsonNode response = client.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .headers(headers -> {
                        if (idempotencyKey != null) {
                            headers.set("Idempotency-Key", idempotencyKey);
                        }
                    })
                    .body(form)
                    .retrieve()
                    .body(JsonNode.class);
            String id = response == null ? null : response.path("id").asText(null);
            if (id == null) {
                throw new BusinessException(ErrorCode.PAYMENT_FAILED, failureMessage);
            }
            return id;
        } catch (RestClientException exception) {
            throw new BusinessException(ErrorCode.PAYMENT_FAILED, failureMessage);
        }
    }

    private String cents(BigDecimal amount) {
        return amount.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toPlainString();
    }
}
