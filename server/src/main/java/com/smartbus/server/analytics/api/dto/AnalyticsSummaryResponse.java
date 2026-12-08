package com.smartbus.server.analytics.api.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record AnalyticsSummaryResponse(
        LocalDate from,
        LocalDate to,
        long tripCount,
        long completedTrips,
        long cancelledTrips,
        long confirmedBookings,
        long passengers,
        BigDecimal grossRevenue,
        BigDecimal refundedAmount,
        BigDecimal netRevenue,
        double averageRating,
        long feedbackCount,
        double averageOccupancy,
        double onTimeRate) {
}
