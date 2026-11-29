package com.smartbus.server.payments.application;

import java.time.Instant;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookSignatureTest {

    private static final String SECRET = "test-webhook-secret";
    private static final String PAYLOAD = "{\"intentId\":\"sbx_123\",\"status\":\"SUCCEEDED\"}";

    @Test
    void signsAndVerifiesPayload() {
        String header = WebhookSignature.sign(SECRET, PAYLOAD, Instant.now().getEpochSecond());

        assertThat(WebhookSignature.verify(SECRET, PAYLOAD, header, 300)).isTrue();
        assertThat(WebhookSignature.verify(SECRET, PAYLOAD + "tampered", header, 300)).isFalse();
        assertThat(WebhookSignature.verify("wrong-secret", PAYLOAD, header, 300)).isFalse();
    }

    @Test
    void rejectsStaleTimestamp() {
        long stale = Instant.now().minusSeconds(3600).getEpochSecond();
        String header = "t=" + stale + ",v1=" + WebhookSignature.hmacHex(SECRET, stale + "." + PAYLOAD);

        assertThat(WebhookSignature.verify(SECRET, PAYLOAD, header, 300)).isFalse();
    }

    @Test
    void acceptsAnyMatchingSignatureVersion() {
        long timestamp = Instant.now().getEpochSecond();
        String valid = WebhookSignature.hmacHex(SECRET, timestamp + "." + PAYLOAD);
        String header = "t=" + timestamp + ",v1=deadbeef,v1=" + valid;

        assertThat(WebhookSignature.verify(SECRET, PAYLOAD, header, 300)).isTrue();
    }

    @Test
    void rejectsMalformedHeaders() {
        assertThat(WebhookSignature.verify(SECRET, PAYLOAD, null, 300)).isFalse();
        assertThat(WebhookSignature.verify(SECRET, PAYLOAD, "", 300)).isFalse();
        assertThat(WebhookSignature.verify(SECRET, PAYLOAD, "not-a-signature", 300)).isFalse();
        assertThat(WebhookSignature.verify(SECRET, PAYLOAD, "t=abc,v1=deadbeef", 300)).isFalse();
    }
}
