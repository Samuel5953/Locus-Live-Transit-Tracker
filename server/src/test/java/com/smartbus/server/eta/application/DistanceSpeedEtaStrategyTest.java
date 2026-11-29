package com.smartbus.server.eta.application;

import com.smartbus.common.domain.GeoPoint;
import com.smartbus.server.eta.domain.RouteGeometry;
import com.smartbus.server.eta.domain.RoutePoint;
import com.smartbus.server.eta.domain.RouteProgress;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DistanceSpeedEtaStrategyTest {

    private static final Instant NOW = Instant.parse("2026-11-27T08:00:00Z");
    private static final double FALLBACK_SPEED_KMH = 20.0;

    private final DistanceSpeedEtaStrategy strategy = new DistanceSpeedEtaStrategy();
    private final RouteGeometry route = new RouteGeometry(List.of(
            new RoutePoint(1, UUID.randomUUID(), 0.0, 0.0, 0.0, 30),
            new RoutePoint(2, UUID.randomUUID(), 0.0, 0.045, 5.0, 30),
            new RoutePoint(3, UUID.randomUUID(), 0.0, 0.09, 10.0, 30)));

    @Test
    void projectsPositionOntoRouteAndUsesObservedSpeed() {
        EtaEstimate estimate = strategy.estimate(new EtaQuery(
                new GeoPoint(0.0, 0.0225),
                new BigDecimal("30"),
                route,
                10.0,
                NOW,
                FALLBACK_SPEED_KMH));

        assertThat(estimate.traveledDistanceKm()).isCloseTo(2.5, within(0.05));
        assertThat(estimate.remainingDistanceKm()).isCloseTo(7.5, within(0.05));
        assertThat(estimate.effectiveSpeedKmh()).isEqualTo(30.0);
        assertThat(estimate.travelSeconds()).isEqualTo(900);
        assertThat(estimate.estimatedArrival()).isEqualTo(NOW.plusSeconds(900));
        assertThat(estimate.confidence()).isEqualTo(EtaConfidence.HIGH);
        assertThat(estimate.offRoute()).isFalse();
    }

    @Test
    void fallsBackToDefaultSpeedWhenGpsSpeedIsMissing() {
        EtaEstimate estimate = strategy.estimate(new EtaQuery(
                new GeoPoint(0.0, 0.0225),
                null,
                route,
                10.0,
                NOW,
                FALLBACK_SPEED_KMH));

        assertThat(estimate.effectiveSpeedKmh()).isEqualTo(FALLBACK_SPEED_KMH);
        assertThat(estimate.travelSeconds()).isEqualTo(1350);
        assertThat(estimate.confidence()).isEqualTo(EtaConfidence.LOW);
    }

    @Test
    void flagsMediumConfidenceWhenVehicleIsOffRoute() {
        EtaEstimate estimate = strategy.estimate(new EtaQuery(
                new GeoPoint(0.02, 0.0225),
                new BigDecimal("30"),
                route,
                10.0,
                NOW,
                FALLBACK_SPEED_KMH));

        assertThat(estimate.traveledDistanceKm()).isCloseTo(2.5, within(0.05));
        assertThat(estimate.offRoute()).isTrue();
        assertThat(estimate.confidence()).isEqualTo(EtaConfidence.MEDIUM);
    }

    @Test
    void returnsZeroTravelTimeWhenTargetIsBehindTheVehicle() {
        EtaEstimate estimate = strategy.estimate(new EtaQuery(
                new GeoPoint(0.0, 0.0225),
                new BigDecimal("30"),
                route,
                1.0,
                NOW,
                FALLBACK_SPEED_KMH));

        assertThat(estimate.remainingDistanceKm()).isZero();
        assertThat(estimate.travelSeconds()).isZero();
        assertThat(estimate.estimatedArrival()).isEqualTo(NOW);
    }

    @Test
    void capsImplausibleSpeedAndUsesFallbackForSlowObservedSpeed() {
        EtaEstimate fast = strategy.estimate(new EtaQuery(
                new GeoPoint(0.0, 0.0),
                new BigDecimal("500"),
                route,
                10.0,
                NOW,
                FALLBACK_SPEED_KMH));
        assertThat(fast.effectiveSpeedKmh()).isEqualTo(120.0);

        EtaEstimate slow = strategy.estimate(new EtaQuery(
                new GeoPoint(0.0, 0.0),
                new BigDecimal("1"),
                route,
                10.0,
                NOW,
                FALLBACK_SPEED_KMH));
        assertThat(slow.effectiveSpeedKmh()).isEqualTo(FALLBACK_SPEED_KMH);
    }

    @Test
    void locatesPositionOnSinglePointRoute() {
        RouteGeometry single = new RouteGeometry(List.of(
                new RoutePoint(1, UUID.randomUUID(), 28.6139, 77.2090, 0.0, 30)));

        RouteProgress progress = single.locate(new GeoPoint(28.6139, 77.2090));

        assertThat(progress.distanceFromOriginKm()).isZero();
        assertThat(progress.nextStopSequence()).isEqualTo(1);
        assertThat(progress.offRoute()).isFalse();
    }

    private static org.assertj.core.data.Offset<Double> within(double value) {
        return org.assertj.core.data.Offset.offset(value);
    }
}
