package com.smartbus.server.planner.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record JourneyPlanResponse(
        List<JourneyLegResponse> legs,
        int transfers,
        Instant departureAt,
        Instant arrivalAt,
        long durationSeconds,
        BigDecimal totalFare,
        String currency) {
}
