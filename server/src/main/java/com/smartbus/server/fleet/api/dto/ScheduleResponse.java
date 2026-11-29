package com.smartbus.server.fleet.api.dto;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record ScheduleResponse(
        UUID id,
        UUID routeId,
        UUID busId,
        LocalTime departureTime,
        int durationMinutes,
        List<Integer> daysOfWeek,
        BigDecimal fareAmount,
        String currency,
        String seatLayoutCode,
        boolean active) {
}
