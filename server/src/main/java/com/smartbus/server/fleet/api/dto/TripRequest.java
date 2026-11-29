package com.smartbus.server.fleet.api.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;

public record TripRequest(
        @NotNull UUID scheduleId,
        @NotNull LocalDate serviceDate,
        UUID driverId) {
}
