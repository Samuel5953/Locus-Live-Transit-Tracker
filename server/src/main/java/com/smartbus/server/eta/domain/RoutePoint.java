package com.smartbus.server.eta.domain;

import java.util.UUID;

public record RoutePoint(
        int sequence,
        UUID stopId,
        double latitude,
        double longitude,
        double distanceFromOriginKm,
        int dwellSeconds) {
}
