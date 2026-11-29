package com.smartbus.server.payments.application;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class WebhookSignature {

    private static final String ALGORITHM = "HmacSHA256";

    private WebhookSignature() {
    }

    public static String sign(String secret, String payload, long timestampSeconds) {
        String signedPayload = timestampSeconds + "." + payload;
        return "t=" + timestampSeconds + ",v1=" + hmacHex(secret, signedPayload);
    }

    public static boolean verify(String secret, String payload, String header, long toleranceSeconds) {
        if (secret == null || secret.isBlank() || header == null || header.isBlank()) {
            return false;
        }
        Long timestamp = null;
        List<String> signatures = new ArrayList<>();
        for (String part : header.split(",")) {
            String[] pair = part.trim().split("=", 2);
            if (pair.length != 2) {
                continue;
            }
            if ("t".equals(pair[0])) {
                timestamp = parseLong(pair[1]);
            } else if ("v1".equals(pair[0])) {
                signatures.add(pair[1]);
            }
        }
        if (timestamp == null || signatures.isEmpty()) {
            return false;
        }
        long tolerance = toleranceSeconds <= 0 ? 300 : toleranceSeconds;
        long now = Instant.now().getEpochSecond();
        if (timestamp < now - tolerance || timestamp > now + tolerance) {
            return false;
        }
        byte[] expected = hmacHex(secret, timestamp + "." + payload).getBytes(StandardCharsets.UTF_8);
        return signatures.stream()
                .anyMatch(signature -> MessageDigest.isEqual(expected, signature.getBytes(StandardCharsets.UTF_8)));
    }

    public static String hmacHex(String secret, String payload) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Could not compute webhook signature", exception);
        }
    }

    private static Long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
