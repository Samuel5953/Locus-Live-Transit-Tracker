package com.smartbus.server.analytics.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.analytics.api.dto.TripAlertResponse;
import com.smartbus.server.analytics.domain.GpsFix;
import com.smartbus.server.analytics.domain.TripAlert;
import com.smartbus.server.analytics.domain.TripAnomaly;
import com.smartbus.server.analytics.domain.TripAnomalyDetector;
import com.smartbus.server.analytics.infrastructure.TripAlertRepository;
import com.smartbus.server.eta.domain.RouteGeometry;
import com.smartbus.server.eta.domain.RoutePoint;
import com.smartbus.server.fleet.domain.BusStop;
import com.smartbus.server.fleet.domain.RouteStop;
import com.smartbus.server.fleet.infrastructure.BusStopRepository;
import com.smartbus.server.fleet.infrastructure.RouteStopRepository;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.domain.Driver;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import com.smartbus.server.identity.infrastructure.DriverRepository;
import com.smartbus.server.notifications.application.NotificationService;
import com.smartbus.server.trips.domain.GpsLocation;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.GpsLocationRepository;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FleetAnomalyService {

    private final TripRepository tripRepository;
    private final GpsLocationRepository gpsLocationRepository;
    private final RouteStopRepository routeStopRepository;
    private final BusStopRepository busStopRepository;
    private final TripAlertRepository tripAlertRepository;
    private final NotificationService notificationService;
    private final BusOperatorRepository busOperatorRepository;
    private final OperatorContextService operatorContextService;
    private final DriverRepository driverRepository;
    private final TripAnomalyDetector detector;
    private final long maxFixAgeSeconds;

    public FleetAnomalyService(
            TripRepository tripRepository,
            GpsLocationRepository gpsLocationRepository,
            RouteStopRepository routeStopRepository,
            BusStopRepository busStopRepository,
            TripAlertRepository tripAlertRepository,
            NotificationService notificationService,
            BusOperatorRepository busOperatorRepository,
            OperatorContextService operatorContextService,
            DriverRepository driverRepository,
            @Value("${analytics.off-route-meters:500}") double offRouteMeters,
            @Value("${analytics.off-route-consecutive-fixes:3}") int offRouteConsecutiveFixes,
            @Value("${analytics.stoppage-minutes:10}") long stoppageMinutes,
            @Value("${analytics.stoppage-speed-kmh:3}") double stoppageSpeedKmh,
            @Value("${analytics.stoppage-radius-meters:75}") double stoppageRadiusMeters,
            @Value("${analytics.anomaly-max-fix-age-seconds:120}") long maxFixAgeSeconds) {
        this.tripRepository = tripRepository;
        this.gpsLocationRepository = gpsLocationRepository;
        this.routeStopRepository = routeStopRepository;
        this.busStopRepository = busStopRepository;
        this.tripAlertRepository = tripAlertRepository;
        this.notificationService = notificationService;
        this.busOperatorRepository = busOperatorRepository;
        this.operatorContextService = operatorContextService;
        this.driverRepository = driverRepository;
        this.detector = new TripAnomalyDetector(
                offRouteMeters, offRouteConsecutiveFixes, stoppageMinutes, stoppageSpeedKmh, stoppageRadiusMeters);
        this.maxFixAgeSeconds = maxFixAgeSeconds;
    }

    @Scheduled(fixedDelayString = "${analytics.anomaly-check-ms:60000}")
    @Transactional
    public void scan() {
        Instant now = Instant.now();
        for (Trip trip : tripRepository.findAllByStatus("IN_PROGRESS")) {
            Optional<GpsLocation> latest = gpsLocationRepository.findTop1ByTripIdOrderByRecordedAtDesc(trip.getId());
            if (latest.isEmpty()
                    || latest.get().getRecordedAt().isBefore(now.minusSeconds(maxFixAgeSeconds))) {
                continue;
            }
            RouteGeometry geometry = geometry(trip);
            if (geometry == null) {
                continue;
            }
            List<GpsFix> fixes = gpsLocationRepository.findTop60ByTripIdOrderByRecordedAtDesc(trip.getId()).stream()
                    .map(location -> new GpsFix(
                            location.getRecordedAt(),
                            location.getLatitude().doubleValue(),
                            location.getLongitude().doubleValue(),
                            location.getSpeedKmh() == null ? 0 : location.getSpeedKmh().doubleValue()))
                    .toList();
            List<TripAnomaly> anomalies = detector.detect(geometry, fixes);
            List<String> activeTypes = new ArrayList<>();
            for (TripAnomaly anomaly : anomalies) {
                activeTypes.add(anomaly.type());
                upsert(trip, anomaly, now);
            }
            resolveCleared(trip, activeTypes, now);
        }
    }

    @Transactional(readOnly = true)
    public List<TripAlertResponse> listForOperator(UUID userId, String status) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        List<TripAlert> alerts = status == null || status.isBlank()
                ? tripAlertRepository.findAllByOperatorIdOrderByDetectedAtDesc(operator.getId())
                : tripAlertRepository.findAllByOperatorIdAndStatusOrderByDetectedAtDesc(
                        operator.getId(), status.toUpperCase());
        return alerts.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<TripAlertResponse> listForTrip(UUID tripId) {
        return tripAlertRepository.findAllByTripIdAndStatusOrderByDetectedAtDesc(tripId, "OPEN").stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public TripAlertResponse resolve(UUID userId, UUID alertId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        TripAlert alert = tripAlertRepository.findByIdAndOperatorId(alertId, operator.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Alert not found"));
        if (!"RESOLVED".equals(alert.getStatus())) {
            alert.setStatus("RESOLVED");
            alert.setResolvedAt(Instant.now());
            alert = tripAlertRepository.save(alert);
        }
        return toResponse(alert);
    }

    private void upsert(Trip trip, TripAnomaly anomaly, Instant now) {
        Optional<TripAlert> existing = tripAlertRepository.findByTripIdAndTypeAndStatus(
                trip.getId(), anomaly.type(), "OPEN");
        if (existing.isPresent()) {
            TripAlert alert = existing.get();
            alert.setSeverity(anomaly.severity());
            alert.setDetail(anomaly.detail());
            alert.setLastSeenAt(now);
            tripAlertRepository.save(alert);
            return;
        }
        TripAlert alert = new TripAlert();
        alert.setTripId(trip.getId());
        alert.setOperatorId(trip.getOperatorId());
        alert.setType(anomaly.type());
        alert.setSeverity(anomaly.severity());
        alert.setStatus("OPEN");
        alert.setDetail(anomaly.detail());
        alert.setDetectedAt(anomaly.detectedAt());
        alert.setLastSeenAt(now);
        TripAlert saved = tripAlertRepository.save(alert);
        notifyRecipients(trip, saved);
    }

    private void resolveCleared(Trip trip, List<String> activeTypes, Instant now) {
        for (TripAlert alert : tripAlertRepository.findAllByTripIdAndStatusOrderByDetectedAtDesc(trip.getId(), "OPEN")) {
            if (!activeTypes.contains(alert.getType())) {
                alert.setStatus("RESOLVED");
                alert.setResolvedAt(now);
                tripAlertRepository.save(alert);
            }
        }
    }

    private void notifyRecipients(Trip trip, TripAlert alert) {
        String title = "STOPPAGE".equals(alert.getType()) ? "Trip stoppage detected" : "Route deviation detected";
        Map<String, Object> data = Map.of(
                "alertId", alert.getId().toString(),
                "tripId", trip.getId().toString(),
                "type", alert.getType(),
                "severity", alert.getSeverity());
        busOperatorRepository.findById(trip.getOperatorId())
                .map(BusOperator::getUserId)
                .ifPresent(userId -> notificationService.create(
                        userId, trip.getId(), "TRIP_ALERT", title, alert.getDetail(), data));
        if (trip.getDriverId() != null) {
            driverRepository.findById(trip.getDriverId())
                    .map(Driver::getUserId)
                    .ifPresent(userId -> notificationService.create(
                            userId, trip.getId(), "TRIP_ALERT", title, alert.getDetail(), data));
        }
    }

    private RouteGeometry geometry(Trip trip) {
        List<RouteStop> ordered = routeStopRepository.findAllByRouteIdOrderByStopSequence(trip.getRouteId());
        if (ordered.isEmpty()) {
            return null;
        }
        Map<UUID, BusStop> stops = busStopRepository.findAllById(ordered.stream()
                        .map(RouteStop::getStopId)
                        .collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(BusStop::getId, Function.identity()));
        List<RoutePoint> points = new ArrayList<>();
        for (RouteStop routeStop : ordered) {
            BusStop stop = stops.get(routeStop.getStopId());
            if (stop == null) {
                return null;
            }
            points.add(new RoutePoint(
                    routeStop.getStopSequence(),
                    stop.getId(),
                    stop.getLatitude().doubleValue(),
                    stop.getLongitude().doubleValue(),
                    routeStop.getDistanceFromOriginKm().doubleValue(),
                    routeStop.getDwellSeconds()));
        }
        return new RouteGeometry(points);
    }

    private TripAlertResponse toResponse(TripAlert alert) {
        return new TripAlertResponse(
                alert.getId(),
                alert.getTripId(),
                alert.getOperatorId(),
                alert.getType(),
                alert.getSeverity(),
                alert.getStatus(),
                alert.getDetail(),
                alert.getDetectedAt(),
                alert.getLastSeenAt(),
                alert.getResolvedAt());
    }
}
