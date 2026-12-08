package com.smartbus.server.analytics.domain;

import java.time.Instant;

public record TripAnomaly(
        String type,
        String severity,
        String detail,
        Instant detectedAt,
        Instant lastFixAt,
        double offRouteMeters,
        long stoppedSeconds) {
}
