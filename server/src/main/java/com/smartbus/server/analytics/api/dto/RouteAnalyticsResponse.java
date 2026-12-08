package com.smartbus.server.analytics.api.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record RouteAnalyticsResponse(
        UUID routeId,
        String routeCode,
        String routeName,
        long trips,
        long confirmedBookings,
        long passengers,
        BigDecimal revenue,
        double averageRating,
        double averageOccupancy) {
}
