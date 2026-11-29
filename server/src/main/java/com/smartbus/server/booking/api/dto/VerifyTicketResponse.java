package com.smartbus.server.booking.api.dto;

import java.time.Instant;
import java.util.UUID;

public record VerifyTicketResponse(
        String result,
        String message,
        UUID ticketId,
        String passengerName,
        String seatNumber,
        UUID tripId,
        Instant verifiedAt) {
}
