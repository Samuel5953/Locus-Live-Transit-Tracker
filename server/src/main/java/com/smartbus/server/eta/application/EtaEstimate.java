package com.smartbus.server.eta.application;

import java.time.Instant;

public record EtaEstimate(
        double traveledDistanceKm,
        double remainingDistanceKm,
        double effectiveSpeedKmh,
        long travelSeconds,
        Instant estimatedArrival,
        EtaConfidence confidence,
        boolean offRoute) {
}
