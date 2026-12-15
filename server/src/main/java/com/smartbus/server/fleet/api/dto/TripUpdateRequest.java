package com.smartbus.server.fleet.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;
import java.util.UUID;

public record TripUpdateRequest(
        @NotNull UUID scheduleId,
        @NotNull LocalDate serviceDate,
        UUID driverId,
        @Pattern(regexp = "SCHEDULED|IN_PROGRESS|COMPLETED|CANCELLED") String status) {
}
