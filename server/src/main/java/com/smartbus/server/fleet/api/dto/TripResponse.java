package com.smartbus.server.fleet.api.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record TripResponse(
        UUID id,
        UUID scheduleId,
        UUID routeId,
        UUID busId,
        UUID driverId,
        LocalDate serviceDate,
        Instant plannedDeparture,
        Instant plannedArrival,
        String status,
        String gpsStatus,
        long seatCount) {
}
