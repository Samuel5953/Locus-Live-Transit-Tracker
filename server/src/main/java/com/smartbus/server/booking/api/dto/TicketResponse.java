package com.smartbus.server.booking.api.dto;

import java.time.Instant;
import java.util.UUID;

public record TicketResponse(
        UUID ticketId,
        String seatNumber,
        String passengerName,
        String qrCode,
        String qrNonce,
        String status,
        Instant issuedAt,
        Instant expiresAt) {
}
