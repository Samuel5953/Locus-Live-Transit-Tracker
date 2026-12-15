package com.smartbus.server.passenger.application;

import com.smartbus.common.domain.GeoPoint;
import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.eta.application.EtaEstimate;
import com.smartbus.server.eta.application.EtaQuery;
import com.smartbus.server.eta.application.EtaStrategy;
import com.smartbus.server.eta.domain.RouteGeometry;
import com.smartbus.server.eta.domain.RoutePoint;
import com.smartbus.server.fleet.domain.Bus;
import com.smartbus.server.fleet.domain.BusStop;
import com.smartbus.server.fleet.domain.Route;
import com.smartbus.server.fleet.domain.RouteStop;
import com.smartbus.server.fleet.domain.Schedule;
import com.smartbus.server.fleet.infrastructure.BusRepository;
import com.smartbus.server.fleet.infrastructure.BusStopRepository;
import com.smartbus.server.fleet.infrastructure.RouteRepository;
import com.smartbus.server.fleet.infrastructure.RouteStopRepository;
import com.smartbus.server.fleet.infrastructure.ScheduleRepository;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import com.smartbus.server.passenger.api.dto.LiveVehicleResponse;
import com.smartbus.server.passenger.api.dto.RouteDetailResponse;
import com.smartbus.server.passenger.api.dto.RouteStopDetailResponse;
import com.smartbus.server.passenger.api.dto.RouteStopSummary;
import com.smartbus.server.passenger.api.dto.ScheduleDetailResponse;
import com.smartbus.server.passenger.api.dto.StopSummaryResponse;
import com.smartbus.server.passenger.api.dto.TripEtaResponse;
import com.smartbus.server.passenger.api.dto.TripSearchResultResponse;
import com.smartbus.server.shared.validation.DateValidation;
import com.smartbus.server.trips.domain.GpsLocation;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.GpsLocationRepository;
import com.smartbus.server.trips.infrastructure.SeatInventoryRepository;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PassengerDiscoveryService {

    private static final List<String> SEARCHABLE_TRIP_STATUSES = List.of("SCHEDULED", "IN_PROGRESS");
    private static final double DEFAULT_FALLBACK_SPEED_KMH = 20.0;

    private final BusStopRepository busStopRepository;
    private final RouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;
    private final ScheduleRepository scheduleRepository;
    private final TripRepository tripRepository;
    private final BusRepository busRepository;
    private final BusOperatorRepository busOperatorRepository;
    private final SeatInventoryRepository seatInventoryRepository;
    private final GpsLocationRepository gpsLocationRepository;
    private final EtaStrategy etaStrategy;

    public PassengerDiscoveryService(
            BusStopRepository busStopRepository,
            RouteRepository routeRepository,
            RouteStopRepository routeStopRepository,
            ScheduleRepository scheduleRepository,
            TripRepository tripRepository,
            BusRepository busRepository,
            BusOperatorRepository busOperatorRepository,
            SeatInventoryRepository seatInventoryRepository,
            GpsLocationRepository gpsLocationRepository,
            EtaStrategy etaStrategy) {
        this.busStopRepository = busStopRepository;
        this.routeRepository = routeRepository;
        this.routeStopRepository = routeStopRepository;
        this.scheduleRepository = scheduleRepository;
        this.tripRepository = tripRepository;
        this.busRepository = busRepository;
        this.busOperatorRepository = busOperatorRepository;
        this.seatInventoryRepository = seatInventoryRepository;
        this.gpsLocationRepository = gpsLocationRepository;
        this.etaStrategy = etaStrategy;
    }

    @Transactional(readOnly = true)
    public List<StopSummaryResponse> searchStops(String query) {
        String normalized = query == null ? "" : query.trim();
        List<BusStop> stops = normalized.isEmpty()
                ? busStopRepository.findTop50ByActiveTrueOrderByNameAsc()
                : busStopRepository.searchActive(normalized);
        return stops.stream().map(this::toStopSummary).toList();
    }

    @Transactional(readOnly = true)
    public List<TripSearchResultResponse> searchTrips(UUID originStopId, UUID destinationStopId, LocalDate date) {
        if (originStopId == null || destinationStopId == null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "Origin and destination stops are required");
        }
        if (originStopId.equals(destinationStopId)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "Origin and destination stops must differ");
        }
        DateValidation.validateSearchDate(date);
        LocalDate serviceDate = date == null ? LocalDate.now() : date;

        Map<UUID, RouteStop> originByRoute = routeStopRepository.findAllByStopId(originStopId).stream()
                .collect(Collectors.toMap(RouteStop::getRouteId, Function.identity(), (left, right) -> left));
        Map<UUID, RouteStop> destinationByRoute = routeStopRepository.findAllByStopId(destinationStopId).stream()
                .collect(Collectors.toMap(RouteStop::getRouteId, Function.identity(), (left, right) -> left));

        Set<UUID> candidateRouteIds = new HashSet<>(originByRoute.keySet());
        candidateRouteIds.retainAll(destinationByRoute.keySet());
        candidateRouteIds.removeIf(routeId -> originByRoute.get(routeId).getStopSequence()
                >= destinationByRoute.get(routeId).getStopSequence());
        if (candidateRouteIds.isEmpty()) {
            return List.of();
        }

        Map<UUID, Route> routes = routeRepository.findAllById(candidateRouteIds).stream()
                .filter(Route::isActive)
                .collect(Collectors.toMap(Route::getId, Function.identity()));
        if (routes.isEmpty()) {
            return List.of();
        }

        List<Trip> trips = tripRepository.findAllByRouteIdInAndServiceDateAndStatusIn(
                routes.keySet(), serviceDate, SEARCHABLE_TRIP_STATUSES);
        if (trips.isEmpty()) {
            return List.of();
        }

        Map<UUID, Schedule> schedules = scheduleRepository.findAllById(tripScheduleIds(trips)).stream()
                .collect(Collectors.toMap(Schedule::getId, Function.identity()));
        Map<UUID, Bus> buses = busRepository.findAllById(tripBusIds(trips)).stream()
                .collect(Collectors.toMap(Bus::getId, Function.identity()));
        Map<UUID, BusOperator> operators = busOperatorRepository.findAllById(routes.values().stream()
                        .map(Route::getOperatorId)
                        .collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(BusOperator::getId, Function.identity()));

        Map<UUID, List<RouteStop>> routeStops = routes.keySet().stream()
                .collect(Collectors.toMap(Function.identity(),
                        routeId -> routeStopRepository.findAllByRouteIdOrderByStopSequence(routeId)));
        Set<UUID> stopIds = routeStops.values().stream()
                .flatMap(List::stream)
                .map(RouteStop::getStopId)
                .collect(Collectors.toSet());
        stopIds.add(originStopId);
        stopIds.add(destinationStopId);
        Map<UUID, BusStop> stops = busStopRepository.findAllById(stopIds).stream()
                .collect(Collectors.toMap(BusStop::getId, Function.identity()));

        List<TripSearchResultResponse> results = new ArrayList<>();
        for (Trip trip : trips) {
            Route route = routes.get(trip.getRouteId());
            if (route == null) {
                continue;
            }
            List<RouteStop> ordered = routeStops.getOrDefault(route.getId(), List.of());
            RouteStop origin = findStop(ordered, originStopId);
            RouteStop destination = findStop(ordered, destinationStopId);
            if (origin == null || destination == null) {
                continue;
            }
            RouteGeometry geometry = geometry(ordered, stops);
            Schedule schedule = trip.getScheduleId() == null ? null : schedules.get(trip.getScheduleId());
            results.add(toSearchResult(trip, route, origin, destination, geometry, schedule,
                    buses.get(trip.getBusId()),
                    operators.get(route.getOperatorId()),
                    stops));
        }

        results.sort(Comparator.comparing(TripSearchResultResponse::scheduledDepartureAtOrigin));
        return results;
    }

    @Transactional(readOnly = true)
    public RouteDetailResponse routeDetail(UUID routeId) {
        Route route = routeRepository.findById(routeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Route not found"));
        List<RouteStop> ordered = routeStopRepository.findAllByRouteIdOrderByStopSequence(routeId);
        Map<UUID, BusStop> stops = busStopRepository.findAllById(ordered.stream()
                        .map(RouteStop::getStopId)
                        .collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(BusStop::getId, Function.identity()));
        List<RouteStopDetailResponse> stopDetails = ordered.stream()
                .map(routeStop -> toRouteStopDetail(routeStop, stops.get(routeStop.getStopId())))
                .toList();
        List<ScheduleDetailResponse> schedules = scheduleRepository.findAllByRouteId(routeId).stream()
                .map(this::toScheduleDetail)
                .toList();
        List<LiveVehicleResponse> liveVehicles = tripRepository
                .findAllByRouteIdAndServiceDateAndStatusIn(routeId, LocalDate.now(), List.of("IN_PROGRESS"))
                .stream()
                .map(this::toLiveVehicle)
                .toList();
        String operatorName = busOperatorRepository.findById(route.getOperatorId())
                .map(BusOperator::getCompanyName)
                .orElse(null);
        return new RouteDetailResponse(
                route.getId(),
                route.getCode(),
                route.getName(),
                operatorName,
                route.getDistanceKm(),
                route.isActive(),
                stopDetails,
                schedules,
                liveVehicles);
    }

    @Transactional(readOnly = true)
    public TripEtaResponse tripEta(UUID tripId, UUID destinationStopId) {
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Trip not found"));
        Route route = routeRepository.findById(trip.getRouteId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Route not found"));
        List<RouteStop> ordered = routeStopRepository.findAllByRouteIdOrderByStopSequence(route.getId());
        RouteStop destination = findStop(ordered, destinationStopId);
        if (destination == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Destination stop is not on this route");
        }
        Map<UUID, BusStop> stops = busStopRepository.findAllById(ordered.stream()
                        .map(RouteStop::getStopId)
                        .collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(BusStop::getId, Function.identity()));
        BusStop destinationStop = stops.get(destination.getStopId());
        RouteGeometry geometry = geometry(ordered, stops);
        Schedule schedule = trip.getScheduleId() == null
                ? null
                : scheduleRepository.findById(trip.getScheduleId()).orElse(null);
        Instant scheduledArrival = interpolate(
                trip.getPlannedDeparture(),
                trip.getPlannedArrival(),
                fraction(route, destination.getDistanceFromOriginKm()));

        Optional<GpsLocation> latest = gpsLocationRepository.findTop1ByTripIdOrderByRecordedAtDesc(trip.getId());
        BigDecimal latitude = latest.map(GpsLocation::getLatitude).orElse(trip.getCurrentLatitude());
        BigDecimal longitude = latest.map(GpsLocation::getLongitude).orElse(trip.getCurrentLongitude());
        if (latitude == null || longitude == null) {
            return new TripEtaResponse(
                    trip.getId(),
                    route.getId(),
                    route.getCode(),
                    destination.getStopId(),
                    destinationStop == null ? null : destinationStop.getName(),
                    trip.getGpsStatus(),
                    scheduledArrival,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    false,
                    Instant.now());
        }

        EtaEstimate estimate = etaStrategy.estimate(new EtaQuery(
                new GeoPoint(latitude.doubleValue(), longitude.doubleValue()),
                latest.map(GpsLocation::getSpeedKmh).orElse(null),
                geometry,
                destination.getDistanceFromOriginKm().doubleValue(),
                Instant.now(),
                fallbackSpeed(route, schedule)));
        long delaySeconds = Duration.between(scheduledArrival, estimate.estimatedArrival()).getSeconds();
        return new TripEtaResponse(
                trip.getId(),
                route.getId(),
                route.getCode(),
                destination.getStopId(),
                destinationStop == null ? null : destinationStop.getName(),
                trip.getGpsStatus(),
                scheduledArrival,
                estimate.estimatedArrival(),
                delaySeconds,
                BigDecimal.valueOf(estimate.remainingDistanceKm()).setScale(3, RoundingMode.HALF_UP),
                BigDecimal.valueOf(estimate.traveledDistanceKm()).setScale(3, RoundingMode.HALF_UP),
                BigDecimal.valueOf(estimate.effectiveSpeedKmh()).setScale(1, RoundingMode.HALF_UP),
                estimate.confidence().name(),
                true,
                Instant.now());
    }

    private TripSearchResultResponse toSearchResult(
            Trip trip,
            Route route,
            RouteStop origin,
            RouteStop destination,
            RouteGeometry geometry,
            Schedule schedule,
            Bus bus,
            BusOperator operator,
            Map<UUID, BusStop> stops) {
        Instant scheduledDeparture = interpolate(trip.getPlannedDeparture(), trip.getPlannedArrival(),
                fraction(route, origin.getDistanceFromOriginKm()));
        Instant scheduledArrival = interpolate(trip.getPlannedDeparture(), trip.getPlannedArrival(),
                fraction(route, destination.getDistanceFromOriginKm()));

        Instant estimatedDeparture = null;
        Instant estimatedArrival = null;
        Long delaySeconds = null;
        String confidence = null;
        boolean etaAvailable = false;

        Optional<GpsLocation> latest = gpsLocationRepository.findTop1ByTripIdOrderByRecordedAtDesc(trip.getId());
        BigDecimal latitude = latest.map(GpsLocation::getLatitude).orElse(trip.getCurrentLatitude());
        BigDecimal longitude = latest.map(GpsLocation::getLongitude).orElse(trip.getCurrentLongitude());
        if (latitude != null && longitude != null) {
            GeoPoint current = new GeoPoint(latitude.doubleValue(), longitude.doubleValue());
            BigDecimal observedSpeed = latest.map(GpsLocation::getSpeedKmh).orElse(null);
            double fallbackSpeed = fallbackSpeed(route, schedule);
            Instant now = Instant.now();

            EtaEstimate destinationEstimate = etaStrategy.estimate(new EtaQuery(
                    current,
                    observedSpeed,
                    geometry,
                    destination.getDistanceFromOriginKm().doubleValue(),
                    now,
                    fallbackSpeed));
            EtaEstimate originEstimate = etaStrategy.estimate(new EtaQuery(
                    current,
                    observedSpeed,
                    geometry,
                    origin.getDistanceFromOriginKm().doubleValue(),
                    now,
                    fallbackSpeed));

            estimatedArrival = destinationEstimate.estimatedArrival();
            estimatedDeparture = originEstimate.remainingDistanceKm() <= 0
                    ? (trip.getActualDeparture() == null ? scheduledDeparture : trip.getActualDeparture())
                    : originEstimate.estimatedArrival();
            delaySeconds = Duration.between(scheduledArrival, estimatedArrival).getSeconds();
            confidence = destinationEstimate.confidence().name();
            etaAvailable = true;
        }

        long availableSeats = seatInventoryRepository.countByTripIdAndStatus(trip.getId(), "AVAILABLE");
        return new TripSearchResultResponse(
                trip.getId(),
                route.getId(),
                route.getCode(),
                route.getName(),
                operator == null ? null : operator.getCompanyName(),
                bus == null ? null : bus.getRegistrationNumber(),
                trip.getServiceDate(),
                trip.getStatus(),
                trip.getGpsStatus(),
                schedule == null ? null : schedule.getFareAmount(),
                schedule == null ? null : schedule.getCurrency(),
                availableSeats,
                bus != null && bus.isHasReservedSeats(),
                toRouteStopSummary(origin, stops.get(origin.getStopId())),
                toRouteStopSummary(destination, stops.get(destination.getStopId())),
                route.getDistanceKm(),
                scheduledDeparture,
                scheduledArrival,
                estimatedDeparture,
                estimatedArrival,
                delaySeconds,
                etaAvailable,
                confidence);
    }

    private RouteGeometry geometry(List<RouteStop> ordered, Map<UUID, BusStop> stops) {
        List<RoutePoint> points = new ArrayList<>();
        for (RouteStop routeStop : ordered) {
            BusStop stop = stops.get(routeStop.getStopId());
            if (stop == null) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "Route stop not found");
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

    private RouteStop findStop(List<RouteStop> ordered, UUID stopId) {
        return ordered.stream()
                .filter(routeStop -> routeStop.getStopId().equals(stopId))
                .findFirst()
                .orElse(null);
    }

    private double fraction(Route route, BigDecimal distanceFromOriginKm) {
        if (route.getDistanceKm() == null || route.getDistanceKm().signum() == 0) {
            return 0;
        }
        return distanceFromOriginKm.doubleValue() / route.getDistanceKm().doubleValue();
    }

    private Instant interpolate(Instant departure, Instant arrival, double fraction) {
        double clamped = Math.max(0, Math.min(1, fraction));
        long totalMillis = Duration.between(departure, arrival).toMillis();
        return departure.plusMillis(Math.round(totalMillis * clamped));
    }

    private double fallbackSpeed(Route route, Schedule schedule) {
        if (schedule != null && schedule.getDurationMinutes() > 0 && route.getDistanceKm() != null) {
            double speed = route.getDistanceKm().doubleValue() / (schedule.getDurationMinutes() / 60.0);
            if (speed > 0) {
                return speed;
            }
        }
        return DEFAULT_FALLBACK_SPEED_KMH;
    }

    private Set<UUID> tripScheduleIds(List<Trip> trips) {
        return trips.stream()
                .map(Trip::getScheduleId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
    }

    private Set<UUID> tripBusIds(List<Trip> trips) {
        return trips.stream().map(Trip::getBusId).collect(Collectors.toSet());
    }

    private StopSummaryResponse toStopSummary(BusStop stop) {
        return new StopSummaryResponse(
                stop.getId(),
                stop.getCode(),
                stop.getName(),
                stop.getAddress(),
                stop.getLatitude(),
                stop.getLongitude());
    }

    private RouteStopSummary toRouteStopSummary(RouteStop routeStop, BusStop stop) {
        return new RouteStopSummary(
                routeStop.getStopId(),
                stop == null ? null : stop.getCode(),
                stop == null ? null : stop.getName(),
                stop == null ? null : stop.getLatitude(),
                stop == null ? null : stop.getLongitude(),
                routeStop.getStopSequence(),
                routeStop.getDistanceFromOriginKm());
    }

    private RouteStopDetailResponse toRouteStopDetail(RouteStop routeStop, BusStop stop) {
        return new RouteStopDetailResponse(
                routeStop.getStopId(),
                stop == null ? null : stop.getCode(),
                stop == null ? null : stop.getName(),
                stop == null ? null : stop.getAddress(),
                stop == null ? null : stop.getLatitude(),
                stop == null ? null : stop.getLongitude(),
                routeStop.getStopSequence(),
                routeStop.getDistanceFromOriginKm(),
                routeStop.getDwellSeconds());
    }

    private ScheduleDetailResponse toScheduleDetail(Schedule schedule) {
        List<Integer> days = schedule.getDaysOfWeek() == null
                ? List.of()
                : Arrays.asList(schedule.getDaysOfWeek());
        return new ScheduleDetailResponse(
                schedule.getId(),
                schedule.getDepartureTime(),
                schedule.getDurationMinutes(),
                days,
                schedule.getFareAmount(),
                schedule.getCurrency(),
                schedule.getSeatLayoutCode(),
                schedule.isActive());
    }

    private LiveVehicleResponse toLiveVehicle(Trip trip) {
        Optional<GpsLocation> latest = gpsLocationRepository.findTop1ByTripIdOrderByRecordedAtDesc(trip.getId());
        Bus bus = busRepository.findById(trip.getBusId()).orElse(null);
        return new LiveVehicleResponse(
                trip.getId(),
                bus == null ? null : bus.getRegistrationNumber(),
                trip.getStatus(),
                trip.getGpsStatus(),
                latest.map(GpsLocation::getLatitude).orElse(trip.getCurrentLatitude()),
                latest.map(GpsLocation::getLongitude).orElse(trip.getCurrentLongitude()),
                latest.map(GpsLocation::getSpeedKmh).orElse(null),
                latest.map(GpsLocation::getRecordedAt).orElse(trip.getLastLocationAt()));
    }
}
