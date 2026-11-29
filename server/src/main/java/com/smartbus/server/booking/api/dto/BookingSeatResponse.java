package com.smartbus.server.booking.api.dto;

import java.math.BigDecimal;

public record BookingSeatResponse(
        String seatNumber,
        BigDecimal fareAmount) {
}
