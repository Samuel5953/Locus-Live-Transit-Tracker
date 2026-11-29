package com.smartbus.server.eta.application;

import com.smartbus.common.domain.GeoPoint;
import com.smartbus.server.eta.domain.RouteGeometry;
import java.math.BigDecimal;
import java.time.Instant;

public record EtaQuery(
        GeoPoint currentPosition,
        BigDecimal observedSpeedKmh,
        RouteGeometry route,
        double targetDistanceFromOriginKm,
        Instant now,
        double fallbackSpeedKmh) {
}
