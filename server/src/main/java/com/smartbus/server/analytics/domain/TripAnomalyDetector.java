package com.smartbus.server.analytics.domain;

import com.smartbus.common.domain.GeoPoint;
import com.smartbus.server.eta.domain.RouteGeometry;
import com.smartbus.server.eta.domain.RouteProgress;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class TripAnomalyDetector {

    private final double offRouteMeters;
    private final int offRouteConsecutiveFixes;
    private final long stoppageSeconds;
    private final double stoppageSpeedKmh;
    private final double stoppageRadiusMeters;

    public TripAnomalyDetector(
            double offRouteMeters,
            int offRouteConsecutiveFixes,
            long stoppageMinutes,
            double stoppageSpeedKmh,
            double stoppageRadiusMeters) {
        this.offRouteMeters = offRouteMeters;
        this.offRouteConsecutiveFixes = Math.max(1, offRouteConsecutiveFixes);
        this.stoppageSeconds = Math.max(1, stoppageMinutes) * 60L;
        this.stoppageSpeedKmh = stoppageSpeedKmh;
        this.stoppageRadiusMeters = stoppageRadiusMeters;
    }

    public List<TripAnomaly> detect(RouteGeometry geometry, List<GpsFix> fixes) {
        if (geometry == null || fixes == null || fixes.isEmpty()) {
            return List.of();
        }
        List<GpsFix> ordered = new ArrayList<>(fixes);
        ordered.sort(Comparator.comparing(GpsFix::recordedAt));
        List<TripAnomaly> anomalies = new ArrayList<>();

        TripAnomaly deviation = detectDeviation(geometry, ordered);
        if (deviation != null) {
            anomalies.add(deviation);
        }
        TripAnomaly stoppage = detectStoppage(ordered);
        if (stoppage != null) {
            anomalies.add(stoppage);
        }
        return anomalies;
    }

    private TripAnomaly detectDeviation(RouteGeometry geometry, List<GpsFix> ordered) {
        int consecutive = 0;
        double latestDistance = 0;
        Instant latestAt = null;
        for (int index = ordered.size() - 1; index >= 0; index--) {
            GpsFix fix = ordered.get(index);
            RouteProgress progress = geometry.locate(new GeoPoint(fix.latitude(), fix.longitude()));
            double meters = progress.offRouteDistanceKm() * 1000.0;
            if (meters <= offRouteMeters) {
                break;
            }
            consecutive++;
            if (latestAt == null) {
                latestDistance = meters;
                latestAt = fix.recordedAt();
            }
        }
        if (consecutive < offRouteConsecutiveFixes) {
            return null;
        }
        String severity = latestDistance >= offRouteMeters * 2 ? "HIGH" : "MEDIUM";
        return new TripAnomaly(
                "DEVIATION",
                severity,
                String.format("Vehicle is %.0f m from the planned route for %d fixes", latestDistance, consecutive),
                latestAt,
                latestAt,
                latestDistance,
                0);
    }

    private TripAnomaly detectStoppage(List<GpsFix> ordered) {
        if (ordered.size() < 2) {
            return null;
        }
        GpsFix latest = ordered.get(ordered.size() - 1);
        if (latest.speedKmh() > stoppageSpeedKmh) {
            return null;
        }
        GeoPoint anchor = new GeoPoint(latest.latitude(), latest.longitude());
        Instant clusterStart = latest.recordedAt();
        for (int index = ordered.size() - 2; index >= 0; index--) {
            GpsFix fix = ordered.get(index);
            GeoPoint point = new GeoPoint(fix.latitude(), fix.longitude());
            double distanceMeters = point.distanceKmTo(anchor) * 1000.0;
            if (distanceMeters > stoppageRadiusMeters || fix.speedKmh() > stoppageSpeedKmh) {
                break;
            }
            clusterStart = fix.recordedAt();
        }
        long stopped = Duration.between(clusterStart, latest.recordedAt()).getSeconds();
        if (stopped < stoppageSeconds) {
            return null;
        }
        String severity = stopped >= stoppageSeconds * 2 ? "HIGH" : "MEDIUM";
        return new TripAnomaly(
                "STOPPAGE",
                severity,
                String.format("Vehicle has been stationary for %d minutes", stopped / 60),
                latest.recordedAt(),
                latest.recordedAt(),
                0,
                stopped);
    }
}
