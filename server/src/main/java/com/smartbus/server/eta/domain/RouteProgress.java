package com.smartbus.server.eta.domain;

public record RouteProgress(
        double distanceFromOriginKm,
        int nextStopSequence,
        boolean offRoute,
        double offRouteDistanceKm) {
}
