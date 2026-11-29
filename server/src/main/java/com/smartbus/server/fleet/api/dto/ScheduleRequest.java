package com.smartbus.server.fleet.api.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record ScheduleRequest(
        @NotNull UUID routeId,
        @NotNull UUID busId,
        @NotNull LocalTime departureTime,
        @Min(1) int durationMinutes,
        @NotEmpty List<@Min(0) @Max(6) Integer> daysOfWeek,
        @NotNull @DecimalMin("0.0") BigDecimal fareAmount,
        @Size(min = 3, max = 3) String currency,
        @Size(max = 40) String seatLayoutCode,
        Boolean active) {
}
