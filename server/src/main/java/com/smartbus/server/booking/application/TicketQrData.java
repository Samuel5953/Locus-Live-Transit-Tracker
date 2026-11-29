package com.smartbus.server.booking.application;

import java.time.Instant;
import java.util.UUID;

public record TicketQrData(
        UUID ticketId,
        UUID bookingId,
        UUID tripId,
        String seatNumber,
        UUID boardingStopId,
        UUID alightingStopId,
        String qrNonce,
        Instant issuedAt,
        Instant expiresAt) {

    public String canonical() {
        return String.join("|",
                ticketId.toString(),
                bookingId.toString(),
                tripId.toString(),
                seatNumber == null ? "" : seatNumber,
                boardingStopId.toString(),
                alightingStopId.toString(),
                qrNonce,
                Long.toString(issuedAt.getEpochSecond()),
                Long.toString(expiresAt.getEpochSecond()));
    }
}
