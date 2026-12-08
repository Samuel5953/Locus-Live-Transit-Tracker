package com.smartbus.server.analytics;

import com.smartbus.server.analytics.domain.GpsFix;
import com.smartbus.server.analytics.domain.TripAnomaly;
import com.smartbus.server.analytics.domain.TripAnomalyDetector;
import com.smartbus.server.eta.domain.RouteGeometry;
import com.smartbus.server.eta.domain.RoutePoint;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TripAnomalyDetectorTest {

    private static final Instant START = Instant.parse("2026-01-01T08:00:00Z");

    @Test
    void detectsConsecutiveOffRouteFixes() {
        TripAnomalyDetector detector = new TripAnomalyDetector(500, 3, 10, 3, 75);
        List<GpsFix> fixes = List.of(
                fix(0, 0.02, 0, 40),
                fix(1, 0.02, 0, 40),
                fix(2, 0.02, 0, 40));

        List<TripAnomaly> anomalies = detector.detect(geometry(), fixes);

        assertThat(anomalies).anyMatch(anomaly -> anomaly.type().equals("DEVIATION"));
    }

    @Test
    void ignoresSingleOffRouteFix() {
        TripAnomalyDetector detector = new TripAnomalyDetector(500, 3, 10, 3, 75);
        List<GpsFix> fixes = List.of(
                fix(0, 0.02, 0, 40),
                fix(1, 0, 0.01, 40),
                fix(2, 0, 0.02, 40));

        assertThat(detector.detect(geometry(), fixes))
                .noneMatch(anomaly -> anomaly.type().equals("DEVIATION"));
    }

    @Test
    void detectsStoppage() {
        TripAnomalyDetector detector = new TripAnomalyDetector(500, 3, 10, 3, 75);
        List<GpsFix> fixes = List.of(
                fix(0, 0, 0.01, 0),
                fix(6, 0, 0.01, 0),
                fix(12, 0, 0.01, 0));

        List<TripAnomaly> anomalies = detector.detect(geometry(), fixes);

        assertThat(anomalies).anyMatch(anomaly -> anomaly.type().equals("STOPPAGE"));
    }

    @Test
    void ignoresNormalMovement() {
        TripAnomalyDetector detector = new TripAnomalyDetector(500, 3, 10, 3, 75);
        List<GpsFix> fixes = List.of(
                fix(0, 0, 0.01, 40),
                fix(6, 0, 0.02, 40),
                fix(12, 0, 0.03, 40));

        assertThat(detector.detect(geometry(), fixes)).isEmpty();
    }

    private GpsFix fix(long minutes, double latitude, double longitude, double speedKmh) {
        return new GpsFix(START.plusSeconds(minutes * 60), latitude, longitude, speedKmh);
    }

    private RouteGeometry geometry() {
        return new RouteGeometry(List.of(
                new RoutePoint(0, UUID.randomUUID(), 0, 0, 0, 30),
                new RoutePoint(1, UUID.randomUUID(), 0, 0.1, 11, 30)));
    }
}
