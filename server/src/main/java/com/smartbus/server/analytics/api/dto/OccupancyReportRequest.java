package com.smartbus.server.analytics.api.dto;

import jakarta.validation.constraints.Min;

public record OccupancyReportRequest(@Min(0) int passengerCount) {
}
