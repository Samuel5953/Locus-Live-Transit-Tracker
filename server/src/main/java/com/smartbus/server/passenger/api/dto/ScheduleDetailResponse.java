package com.smartbus.server.passenger.api.dto;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record ScheduleDetailResponse(
        UUID scheduleId,
        LocalTime departureTime,
        int durationMinutes,
        List<Integer> daysOfWeek,
        BigDecimal fareAmount,
        String currency,
        String seatLayoutCode,
        boolean active) {
}
