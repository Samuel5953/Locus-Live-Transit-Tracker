package com.smartbus.server.planner.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record RouteLine(
        UUID tripId,
        UUID routeId,
        String routeCode,
        String routeName,
        String operatorName,
        String busRegistration,
        BigDecimal fareAmount,
        String currency,
        long availableSeats,
        List<StopCall> calls) {
}
