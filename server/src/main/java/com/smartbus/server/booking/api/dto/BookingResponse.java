package com.smartbus.server.booking.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record BookingResponse(
        UUID bookingId,
        String reference,
        String status,
        UUID tripId,
        UUID routeId,
        String routeCode,
        String routeName,
        UUID boardingStopId,
        String boardingStopName,
        UUID alightingStopId,
        String alightingStopName,
        int passengerCount,
        BigDecimal fareAmount,
        String currency,
        Instant expiresAt,
        Instant createdAt,
        List<BookingSeatResponse> seats,
        List<TicketResponse> tickets) {
}
