package com.smartbus.server.tracking.application;

import com.smartbus.common.domain.Role;
import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.fleet.domain.Bus;
import com.smartbus.server.fleet.domain.Route;
import com.smartbus.server.fleet.infrastructure.BusRepository;
import com.smartbus.server.fleet.infrastructure.RouteRepository;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.Driver;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.DriverRepository;
import com.smartbus.server.tracking.api.dto.LiveTripResponse;
import com.smartbus.server.tracking.api.dto.LocationRequest;
import com.smartbus.server.tracking.api.dto.LocationResponse;
import com.smartbus.server.tracking.infrastructure.TrackingWebSocketHandler;
import com.smartbus.server.trips.domain.GpsLocation;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.GpsLocationRepository;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TrackingService {

    private final TripRepository tripRepository;
    private final GpsLocationRepository gpsLocationRepository;
    private final RouteRepository routeRepository;
    private final BusRepository busRepository;
    private final DriverRepository driverRepository;
    private final AppUserRepository appUserRepository;
    private final OperatorContextService operatorContextService;
    private final DriverContextService driverContextService;
    private final TrackingWebSocketHandler webSocketHandler;
    private final long staleAfterSeconds;

    public TrackingService(
            TripRepository tripRepository,
            GpsLocationRepository gpsLocationRepository,
            RouteRepository routeRepository,
            BusRepository busRepository,
            DriverRepository driverRepository,
            AppUserRepository appUserRepository,
            OperatorContextService operatorContextService,
            DriverContextService driverContextService,
            TrackingWebSocketHandler webSocketHandler,
            @Value("${tracking.stale-after-seconds:30}") long staleAfterSeconds) {
        this.tripRepository = tripRepository;
        this.gpsLocationRepository = gpsLocationRepository;
        this.routeRepository = routeRepository;
        this.busRepository = busRepository;
        this.driverRepository = driverRepository;
        this.appUserRepository = appUserRepository;
        this.operatorContextService = operatorContextService;
        this.driverContextService = driverContextService;
        this.webSocketHandler = webSocketHandler;
        this.staleAfterSeconds = staleAfterSeconds;
    }

    @Transactional
    public LocationResponse ingest(UUID userId, UUID tripId, LocationRequest request) {
        Driver driver = driverContextService.requireDriver(userId);
        Trip trip = tripRepository.findByIdAndDriverId(tripId, driver.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Trip not found"));
        if (!"IN_PROGRESS".equals(trip.getStatus())) {
            throw new BusinessException(ErrorCode.TRIP_NOT_ACTIVE, "Start the trip before sending GPS updates");
        }
        return record(trip, request.latitude(), request.longitude(), request.speedKmh(),
                request.headingDeg(), request.accuracyM(), request.recordedAt(), "DEVICE");
    }

    @Transactional
    public LocationResponse recordDemo(
            UUID tripId,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal speedKmh,
            BigDecimal headingDeg,
            BigDecimal accuracyM,
            Instant recordedAt) {
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Trip not found"));
        if (!"IN_PROGRESS".equals(trip.getStatus())) {
            throw new BusinessException(ErrorCode.TRIP_NOT_ACTIVE, "Demo trip is not in progress");
        }
        return record(trip, latitude, longitude, speedKmh, headingDeg, accuracyM, recordedAt, "DEMO");
    }

    public List<LiveTripResponse> live(UserDetails principal) {
        UUID userId = UUID.fromString(principal.getUsername());
        Role role = roleOf(principal);
        List<Trip> trips = switch (role) {
            case OPERATOR -> tripRepository.findAllByStatusAndOperatorId(
                    "IN_PROGRESS", operatorContextService.requireVerifiedOperator(userId).getId());
            case DRIVER -> tripRepository.findAllByDriverIdAndStatus(
                    driverContextService.requireDriver(userId).getId(), "IN_PROGRESS");
            default -> tripRepository.findAllByStatus("IN_PROGRESS");
        };
        return toLiveResponses(trips);
    }

    public List<LocationResponse> history(UUID userId, UUID tripId) {
        Driver driver = driverContextService.requireDriver(userId);
        tripRepository.findByIdAndDriverId(tripId, driver.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Trip not found"));
        return gpsLocationRepository.findTop60ByTripIdOrderByRecordedAtDesc(tripId).stream()
                .map(this::toLocationResponse)
                .toList();
    }

    public void publishTripUpdate(Trip trip) {
        GpsLocation latest = gpsLocationRepository.findTop1ByTripIdOrderByRecordedAtDesc(trip.getId()).orElse(null);
        webSocketHandler.broadcast(toLive(trip, latest));
    }

    @Scheduled(fixedDelayString = "${tracking.stale-check-ms:10000}")
    @Transactional
    public void detectStaleTrips() {
        Instant now = Instant.now();
        Instant cutoff = now.minusSeconds(staleAfterSeconds);
        List<Trip> liveTrips = tripRepository.findAllByGpsStatus("LIVE");
        for (Trip trip : liveTrips) {
            if (trip.getLastLocationAt() == null || trip.getLastLocationAt().isBefore(cutoff)) {
                trip.setGpsStatus("STALE");
                trip.setUpdatedAt(now);
                tripRepository.save(trip);
                publishTripUpdate(trip);
            }
        }
    }

    private LocationResponse record(
            Trip trip,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal speedKmh,
            BigDecimal headingDeg,
            BigDecimal accuracyM,
            Instant recordedAt,
            String source) {
        Instant now = Instant.now();
        Instant recorded = recordedAt == null ? now : recordedAt;

        GpsLocation location = new GpsLocation();
        location.setTripId(trip.getId());
        location.setLatitude(latitude);
        location.setLongitude(longitude);
        location.setSpeedKmh(speedKmh == null ? BigDecimal.ZERO : speedKmh);
        location.setHeadingDeg(headingDeg);
        location.setAccuracyM(accuracyM);
        location.setRecordedAt(recorded);
        location.setReceivedAt(now);
        location.setSource(source);
        GpsLocation saved = gpsLocationRepository.saveAndFlush(location);

        trip.setCurrentLatitude(latitude);
        trip.setCurrentLongitude(longitude);
        trip.setLastLocationAt(recorded);
        trip.setGpsStatus("LIVE");
        trip.setUpdatedAt(now);
        tripRepository.saveAndFlush(trip);

        webSocketHandler.broadcast(toLive(trip, saved));
        return toLocationResponse(saved);
    }

    private List<LiveTripResponse> toLiveResponses(List<Trip> trips) {
        Set<UUID> routeIds = trips.stream().map(Trip::getRouteId).collect(Collectors.toSet());
        Set<UUID> busIds = trips.stream().map(Trip::getBusId).collect(Collectors.toSet());
        Set<UUID> driverIds = trips.stream()
                .map(Trip::getDriverId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());

        Map<UUID, Route> routes = routeRepository.findAllById(routeIds).stream()
                .collect(Collectors.toMap(Route::getId, Function.identity()));
        Map<UUID, Bus> buses = busRepository.findAllById(busIds).stream()
                .collect(Collectors.toMap(Bus::getId, Function.identity()));
        Map<UUID, Driver> drivers = driverRepository.findAllById(driverIds).stream()
                .collect(Collectors.toMap(Driver::getId, Function.identity()));
        Set<UUID> driverUserIds = drivers.values().stream().map(Driver::getUserId).collect(Collectors.toSet());
        Map<UUID, AppUser> driverUsers = appUserRepository.findAllById(driverUserIds).stream()
                .collect(Collectors.toMap(AppUser::getId, Function.identity()));
        Map<UUID, GpsLocation> latestLocations = trips.stream()
                .map(Trip::getId)
                .map(tripId -> gpsLocationRepository.findTop1ByTripIdOrderByRecordedAtDesc(tripId).orElse(null))
                .filter(location -> location != null)
                .collect(Collectors.toMap(GpsLocation::getTripId, Function.identity()));

        return trips.stream()
                .map(trip -> buildLive(
                        trip,
                        latestLocations.get(trip.getId()),
                        routes.get(trip.getRouteId()),
                        buses.get(trip.getBusId()),
                        trip.getDriverId() == null ? null : drivers.get(trip.getDriverId()),
                        driverUsers))
                .toList();
    }

    private LiveTripResponse toLive(Trip trip, GpsLocation location) {
        Route route = routeRepository.findById(trip.getRouteId()).orElse(null);
        Bus bus = busRepository.findById(trip.getBusId()).orElse(null);
        Driver driver = trip.getDriverId() == null
                ? null
                : driverRepository.findById(trip.getDriverId()).orElse(null);
        Map<UUID, AppUser> driverUsers = driver == null
                ? Map.of()
                : appUserRepository.findById(driver.getUserId())
                        .map(user -> Map.of(user.getId(), user))
                        .orElse(Map.of());
        return buildLive(trip, location, route, bus, driver, driverUsers);
    }

    private LiveTripResponse buildLive(
            Trip trip,
            GpsLocation location,
            Route route,
            Bus bus,
            Driver driver,
            Map<UUID, AppUser> driverUsers) {
        AppUser driverUser = driver == null ? null : driverUsers.get(driver.getUserId());
        String gpsStatus = effectiveGpsStatus(trip);
        return new LiveTripResponse(
                trip.getId(),
                trip.getOperatorId(),
                trip.getRouteId(),
                route == null ? null : route.getCode(),
                route == null ? null : route.getName(),
                trip.getBusId(),
                bus == null ? null : bus.getRegistrationNumber(),
                trip.getDriverId(),
                driverUser == null ? null : driverUser.getFullName(),
                trip.getStatus(),
                gpsStatus,
                location == null ? trip.getCurrentLatitude() : location.getLatitude(),
                location == null ? trip.getCurrentLongitude() : location.getLongitude(),
                location == null ? null : location.getSpeedKmh(),
                location == null ? null : location.getHeadingDeg(),
                location == null ? null : location.getAccuracyM(),
                location == null ? null : location.getSource(),
                location == null ? null : location.getRecordedAt(),
                trip.getLastLocationAt(),
                trip.getPlannedDeparture(),
                trip.getPlannedArrival(),
                staleAfterSeconds);
    }

    private LocationResponse toLocationResponse(GpsLocation location) {
        return new LocationResponse(
                location.getTripId(),
                location.getLatitude(),
                location.getLongitude(),
                location.getSpeedKmh(),
                location.getHeadingDeg(),
                location.getAccuracyM(),
                location.getRecordedAt(),
                location.getReceivedAt(),
                "LIVE",
                location.getSource());
    }

    private String effectiveGpsStatus(Trip trip) {
        if (!"LIVE".equals(trip.getGpsStatus()) || trip.getLastLocationAt() == null) {
            return trip.getGpsStatus();
        }
        return trip.getLastLocationAt().isBefore(Instant.now().minusSeconds(staleAfterSeconds))
                ? "STALE"
                : "LIVE";
    }

    private Role roleOf(UserDetails principal) {
        return principal.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith("ROLE_"))
                .map(authority -> Role.valueOf(authority.substring(5)))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN, "Role is missing"));
    }
}
