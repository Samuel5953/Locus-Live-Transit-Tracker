package com.smartbus.server.booking.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record BookingRequest(
        @NotNull UUID tripId,
        @NotNull UUID boardingStopId,
        @NotNull UUID alightingStopId,
        @Min(1) @Max(6) int passengerCount,
        List<String> seatNumbers) {
}
