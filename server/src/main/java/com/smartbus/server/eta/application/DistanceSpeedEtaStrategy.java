package com.smartbus.server.eta.application;

import com.smartbus.server.eta.domain.RouteGeometry;
import com.smartbus.server.eta.domain.RouteProgress;
import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.stereotype.Component;

@Component
public class DistanceSpeedEtaStrategy implements EtaStrategy {

    private static final double MIN_OBSERVED_SPEED_KMH = 3.0;
    private static final double MAX_SPEED_KMH = 120.0;
    private static final double DEFAULT_SPEED_KMH = 20.0;

    @Override
    public EtaEstimate estimate(EtaQuery query) {
        RouteGeometry route = query.route();
        RouteProgress progress = route.locate(query.currentPosition());
        double remainingDistanceKm = Math.max(0, query.targetDistanceFromOriginKm() - progress.distanceFromOriginKm());
        double effectiveSpeedKmh = effectiveSpeed(query.observedSpeedKmh(), query.fallbackSpeedKmh());
        long travelSeconds = Math.round(remainingDistanceKm / effectiveSpeedKmh * 3600.0);
        Instant estimatedArrival = query.now().plusSeconds(travelSeconds);
        return new EtaEstimate(
                progress.distanceFromOriginKm(),
                remainingDistanceKm,
                effectiveSpeedKmh,
                travelSeconds,
                estimatedArrival,
                confidence(query.observedSpeedKmh(), progress),
                progress.offRoute());
    }

    private double effectiveSpeed(BigDecimal observedSpeedKmh, double fallbackSpeedKmh) {
        double fallback = fallbackSpeedKmh > 0 ? fallbackSpeedKmh : DEFAULT_SPEED_KMH;
        double speed = observedSpeedKmh == null ? fallback : observedSpeedKmh.doubleValue();
        if (speed < MIN_OBSERVED_SPEED_KMH) {
            speed = fallback;
        }
        return Math.max(MIN_OBSERVED_SPEED_KMH, Math.min(speed, MAX_SPEED_KMH));
    }

    private EtaConfidence confidence(BigDecimal observedSpeedKmh, RouteProgress progress) {
        if (observedSpeedKmh == null || observedSpeedKmh.doubleValue() < MIN_OBSERVED_SPEED_KMH) {
            return EtaConfidence.LOW;
        }
        return progress.offRoute() ? EtaConfidence.MEDIUM : EtaConfidence.HIGH;
    }
}
