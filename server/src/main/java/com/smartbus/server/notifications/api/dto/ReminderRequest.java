package com.smartbus.server.notifications.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ReminderRequest(
        @NotNull UUID tripId,
        @NotNull UUID stopId,
        @Min(1) @Max(1440) int minutesBefore) {
}
