package com.smartbus.server.passenger.api.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record RouteDetailResponse(
        UUID routeId,
        String code,
        String name,
        String operatorName,
        BigDecimal distanceKm,
        boolean active,
        List<RouteStopDetailResponse> stops,
        List<ScheduleDetailResponse> schedules,
        List<LiveVehicleResponse> liveVehicles) {
}
