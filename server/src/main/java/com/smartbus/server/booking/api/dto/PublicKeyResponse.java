package com.smartbus.server.booking.api.dto;

public record PublicKeyResponse(
        String algorithm,
        String publicKey) {
}
