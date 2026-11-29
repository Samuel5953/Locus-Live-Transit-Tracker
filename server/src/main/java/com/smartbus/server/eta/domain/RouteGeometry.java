package com.smartbus.server.eta.domain;

import com.smartbus.common.domain.GeoPoint;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class RouteGeometry {

    private static final double KM_PER_DEGREE_LATITUDE = 111.195;
    private static final double OFF_ROUTE_THRESHOLD_KM = 0.75;

    private final List<RoutePoint> points;
    private final double totalDistanceKm;

    public RouteGeometry(List<RoutePoint> points) {
        if (points == null || points.isEmpty()) {
            throw new IllegalArgumentException("Route geometry requires at least one point");
        }
        List<RoutePoint> ordered = new ArrayList<>(points);
        ordered.sort(Comparator.comparingInt(RoutePoint::sequence));
        this.points = List.copyOf(ordered);
        this.totalDistanceKm = ordered.get(ordered.size() - 1).distanceFromOriginKm();
    }

    public List<RoutePoint> points() {
        return points;
    }

    public double totalDistanceKm() {
        return totalDistanceKm;
    }

    public RouteProgress locate(GeoPoint position) {
        if (points.size() == 1) {
            RoutePoint only = points.get(0);
            double distance = position.distanceKmTo(new GeoPoint(only.latitude(), only.longitude()));
            return new RouteProgress(0, only.sequence(), distance > OFF_ROUTE_THRESHOLD_KM, distance);
        }

        double bestDistance = Double.MAX_VALUE;
        double bestDistanceAlong = 0;
        int bestNextSequence = points.get(1).sequence();

        for (int index = 0; index < points.size() - 1; index++) {
            RoutePoint from = points.get(index);
            RoutePoint to = points.get(index + 1);
            SegmentProjection projection = project(position, from, to);
            if (projection.distanceKm() < bestDistance) {
                bestDistance = projection.distanceKm();
                bestDistanceAlong = from.distanceFromOriginKm()
                        + projection.fraction() * (to.distanceFromOriginKm() - from.distanceFromOriginKm());
                bestNextSequence = to.sequence();
            }
        }

        double clamped = Math.max(0, Math.min(bestDistanceAlong, totalDistanceKm));
        return new RouteProgress(clamped, bestNextSequence, bestDistance > OFF_ROUTE_THRESHOLD_KM, bestDistance);
    }

    private SegmentProjection project(GeoPoint position, RoutePoint from, RoutePoint to) {
        double meanLatitude = Math.toRadians((from.latitude() + to.latitude()) / 2.0);
        double kmPerDegreeLongitude = KM_PER_DEGREE_LATITUDE * Math.cos(meanLatitude);

        double segmentX = (to.longitude() - from.longitude()) * kmPerDegreeLongitude;
        double segmentY = (to.latitude() - from.latitude()) * KM_PER_DEGREE_LATITUDE;
        double pointX = (position.longitude() - from.longitude()) * kmPerDegreeLongitude;
        double pointY = (position.latitude() - from.latitude()) * KM_PER_DEGREE_LATITUDE;

        double segmentLengthSquared = segmentX * segmentX + segmentY * segmentY;
        double fraction = segmentLengthSquared == 0
                ? 0
                : (pointX * segmentX + pointY * segmentY) / segmentLengthSquared;
        fraction = Math.max(0, Math.min(1, fraction));

        double offsetX = pointX - fraction * segmentX;
        double offsetY = pointY - fraction * segmentY;
        return new SegmentProjection(fraction, Math.hypot(offsetX, offsetY));
    }

    private record SegmentProjection(double fraction, double distanceKm) {
    }
}
