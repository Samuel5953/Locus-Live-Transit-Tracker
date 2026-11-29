package com.smartbus.server.tracking.application;

import com.smartbus.common.domain.Role;
import com.smartbus.server.fleet.api.dto.BusRequest;
import com.smartbus.server.fleet.api.dto.BusResponse;
import com.smartbus.server.fleet.api.dto.BusStopRequest;
import com.smartbus.server.fleet.api.dto.BusStopResponse;
import com.smartbus.server.fleet.api.dto.RouteRequest;
import com.smartbus.server.fleet.api.dto.RouteResponse;
import com.smartbus.server.fleet.api.dto.RouteStopRequest;
import com.smartbus.server.fleet.api.dto.ScheduleRequest;
import com.smartbus.server.fleet.api.dto.ScheduleResponse;
import com.smartbus.server.fleet.api.dto.TripRequest;
import com.smartbus.server.fleet.api.dto.TripResponse;
import com.smartbus.server.fleet.domain.Bus;
import com.smartbus.server.fleet.domain.BusStop;
import com.smartbus.server.fleet.domain.Route;
import com.smartbus.server.fleet.domain.Schedule;
import com.smartbus.server.fleet.infrastructure.BusRepository;
import com.smartbus.server.fleet.infrastructure.BusStopRepository;
import com.smartbus.server.fleet.infrastructure.RouteRepository;
import com.smartbus.server.fleet.infrastructure.ScheduleRepository;
import com.smartbus.server.fleet.application.BusService;
import com.smartbus.server.fleet.application.BusStopService;
import com.smartbus.server.fleet.application.RouteService;
import com.smartbus.server.fleet.application.ScheduleService;
import com.smartbus.server.fleet.application.TripService;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.domain.Driver;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import com.smartbus.server.identity.infrastructure.DriverRepository;
import com.smartbus.server.tracking.api.dto.DemoStartResponse;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class DemoTrackingService {

    private static final Logger log = LoggerFactory.getLogger(DemoTrackingService.class);
    private static final String OPERATOR_EMAIL = "demo.operator@smartbus.local";
    private static final String DRIVER_EMAIL = "demo.driver1@smartbus.local";
    private static final String PASSWORD = "DemoPass123!";
    private static final String[] BUS_REGISTRATIONS = {"DEMO-BUS-01", "DEMO-BUS-02", "DEMO-BUS-03"};
    private static final String[] LICENSES = {"DEMO-LIC-01", "DEMO-LIC-02", "DEMO-LIC-03"};

    private final AppUserRepository appUserRepository;
    private final BusOperatorRepository busOperatorRepository;
    private final DriverRepository driverRepository;
    private final BusRepository busRepository;
    private final BusStopRepository busStopRepository;
    private final RouteRepository routeRepository;
    private final ScheduleRepository scheduleRepository;
    private final TripRepository tripRepository;
    private final BusService busService;
    private final BusStopService busStopService;
    private final RouteService routeService;
    private final ScheduleService scheduleService;
    private final TripService tripService;
    private final TrackingService trackingService;
    private final PasswordEncoder passwordEncoder;
    private final List<UUID> liveTripIds = new CopyOnWriteArrayList<>();
    private final AtomicInteger tick = new AtomicInteger();

    public DemoTrackingService(
            AppUserRepository appUserRepository,
            BusOperatorRepository busOperatorRepository,
            DriverRepository driverRepository,
            BusRepository busRepository,
            BusStopRepository busStopRepository,
            RouteRepository routeRepository,
            ScheduleRepository scheduleRepository,
            TripRepository tripRepository,
            BusService busService,
            BusStopService busStopService,
            RouteService routeService,
            ScheduleService scheduleService,
            TripService tripService,
            TrackingService trackingService,
            PasswordEncoder passwordEncoder) {
        this.appUserRepository = appUserRepository;
        this.busOperatorRepository = busOperatorRepository;
        this.driverRepository = driverRepository;
        this.busRepository = busRepository;
        this.busStopRepository = busStopRepository;
        this.routeRepository = routeRepository;
        this.scheduleRepository = scheduleRepository;
        this.tripRepository = tripRepository;
        this.busService = busService;
        this.busStopService = busStopService;
        this.routeService = routeService;
        this.scheduleService = scheduleService;
        this.tripService = tripService;
        this.trackingService = trackingService;
        this.passwordEncoder = passwordEncoder;
    }

    public DemoStartResponse start() {
        AppUser operatorUser = ensureUser(OPERATOR_EMAIL, "Demo Operator", Role.OPERATOR);
        BusOperator operator = ensureOperator(operatorUser.getId());
        LocalDate today = LocalDate.now();

        BusStopResponse origin = ensureStop(operatorUser.getId(), operator.getId(), "DEMO-A", "Demo Central",
                new BigDecimal("28.6139000"), new BigDecimal("77.2090000"));
        BusStopResponse destination = ensureStop(operatorUser.getId(), operator.getId(), "DEMO-B", "Demo Airport",
                new BigDecimal("28.5562000"), new BigDecimal("77.1000000"));
        RouteResponse route = ensureRoute(operatorUser.getId(), operator.getId(), origin, destination);

        List<UUID> tripIds = new ArrayList<>();
        List<UUID> liveIds = new ArrayList<>();
        for (int index = 0; index < BUS_REGISTRATIONS.length; index++) {
            BusResponse bus = ensureBus(operatorUser.getId(), BUS_REGISTRATIONS[index], 30 - index * 2);
            Driver driver = ensureDriver(operator.getId(), index);
            ScheduleResponse schedule = ensureSchedule(operatorUser.getId(), operator.getId(), route.id(), bus.id(),
                    LocalTime.of(8, index * 15));
            Trip trip = ensureTrip(operatorUser.getId(), schedule.id(), driver.getId(), today);
            tripIds.add(trip.getId());
            if (index < 2) {
                liveIds.add(trip.getId());
            }
        }

        seedLocations(liveIds, tripIds.get(2));
        liveTripIds.clear();
        liveTripIds.addAll(liveIds);
        tick.set(0);
        trackingService.detectStaleTrips();

        return new DemoStartResponse(
                OPERATOR_EMAIL,
                DRIVER_EMAIL,
                PASSWORD,
                tripIds,
                liveIds.size(),
                1);
    }

    @Scheduled(fixedDelayString = "${tracking.demo-interval-ms:2000}")
    public void simulate() {
        if (liveTripIds.isEmpty()) {
            return;
        }
        int currentTick = tick.incrementAndGet();
        int index = 0;
        for (UUID tripId : liveTripIds) {
            try {
                Trip trip = tripRepository.findById(tripId).orElse(null);
                if (trip == null || !"IN_PROGRESS".equals(trip.getStatus())) {
                    liveTripIds.remove(tripId);
                    continue;
                }
                double phase = (currentTick % 180) / 180.0 * Math.PI * 2 + index * 1.7;
                BigDecimal latitude = BigDecimal.valueOf(28.6139 + Math.sin(phase) * 0.03 + index * 0.01);
                BigDecimal longitude = BigDecimal.valueOf(77.2090 + Math.cos(phase) * 0.03 + index * 0.012);
                BigDecimal speed = BigDecimal.valueOf(22 + (currentTick + index * 3) % 18);
                BigDecimal heading = BigDecimal.valueOf((currentTick * 7L + index * 40L) % 360);
                trackingService.recordDemo(
                        tripId,
                        latitude,
                        longitude,
                        speed,
                        heading,
                        new BigDecimal("4.5"),
                        Instant.now());
            } catch (RuntimeException exception) {
                log.debug("Skipped demo GPS update for {}", tripId, exception);
            }
            index++;
        }
    }

    private void seedLocations(List<UUID> liveIds, UUID staleTripId) {
        for (int index = 0; index < liveIds.size(); index++) {
            trackingService.recordDemo(
                    liveIds.get(index),
                    BigDecimal.valueOf(28.6139 + index * 0.01),
                    BigDecimal.valueOf(77.2090 + index * 0.012),
                    BigDecimal.valueOf(26 + index * 4),
                    BigDecimal.valueOf(45 + index * 30),
                    new BigDecimal("4.5"),
                    Instant.now());
        }
        trackingService.recordDemo(
                staleTripId,
                new BigDecimal("28.5850000"),
                new BigDecimal("77.1500000"),
                BigDecimal.valueOf(18),
                BigDecimal.valueOf(120),
                new BigDecimal("8.0"),
                Instant.now().minusSeconds(120));
    }

    private AppUser ensureUser(String email, String fullName, Role role) {
        return appUserRepository.findByEmailIgnoreCase(email).map(existing -> {
            boolean changed = false;
            if (existing.getRole() != role) {
                existing.setRole(role);
                changed = true;
            }
            if (!"ACTIVE".equals(existing.getStatus())) {
                existing.setStatus("ACTIVE");
                changed = true;
            }
            if (changed) {
                existing.setUpdatedAt(Instant.now());
                return appUserRepository.saveAndFlush(existing);
            }
            return existing;
        }).orElseGet(() -> {
            Instant now = Instant.now();
            AppUser user = new AppUser();
            user.setEmail(email.toLowerCase(Locale.ROOT));
            user.setPasswordHash(passwordEncoder.encode(PASSWORD));
            user.setFullName(fullName);
            user.setRole(role);
            user.setStatus("ACTIVE");
            user.setEmailVerified(true);
            user.setCreatedAt(now);
            user.setUpdatedAt(now);
            return appUserRepository.saveAndFlush(user);
        });
    }

    private BusOperator ensureOperator(UUID userId) {
        return busOperatorRepository.findByUserId(userId).map(existing -> {
            if (!"VERIFIED".equals(existing.getStatus())) {
                existing.setStatus("VERIFIED");
                existing.setVerifiedAt(Instant.now());
                existing.setUpdatedAt(Instant.now());
                return busOperatorRepository.saveAndFlush(existing);
            }
            return existing;
        }).orElseGet(() -> {
            Instant now = Instant.now();
            BusOperator operator = new BusOperator();
            operator.setUserId(userId);
            operator.setCompanyName("SmartBus Demo");
            operator.setRegistrationNumber("DEMO-OPS");
            operator.setStatus("VERIFIED");
            operator.setVerifiedAt(now);
            operator.setCreatedAt(now);
            operator.setUpdatedAt(now);
            return busOperatorRepository.saveAndFlush(operator);
        });
    }

    private BusStopResponse ensureStop(
            UUID userId,
            UUID operatorId,
            String code,
            String name,
            BigDecimal latitude,
            BigDecimal longitude) {
        BusStop existing = busStopRepository.findByOperatorIdAndCode(operatorId, code).orElse(null);
        if (existing != null) {
            return new BusStopResponse(existing.getId(), existing.getCode(), existing.getName(),
                    existing.getAddress(), existing.getLatitude(), existing.getLongitude(), existing.isActive());
        }
        return busStopService.create(userId, new BusStopRequest(
                code, name, "Demo stop", latitude, longitude, true));
    }

    private RouteResponse ensureRoute(
            UUID userId,
            UUID operatorId,
            BusStopResponse origin,
            BusStopResponse destination) {
        Route existing = routeRepository.findByOperatorIdAndCode(operatorId, "DEMO-R").orElse(null);
        if (existing != null) {
            return new RouteResponse(existing.getId(), existing.getCode(), existing.getName(),
                    existing.getOriginStopId(), existing.getDestinationStopId(), existing.getDistanceKm(),
                    existing.isActive(), List.of());
        }
        return routeService.create(userId, new RouteRequest(
                "DEMO-R",
                "Demo Central to Airport",
                new BigDecimal("18.5"),
                true,
                List.of(
                        new RouteStopRequest(origin.id(), BigDecimal.ZERO, 60),
                        new RouteStopRequest(destination.id(), new BigDecimal("18.5"), 60))));
    }

    private BusResponse ensureBus(UUID userId, String registrationNumber, int capacity) {
        Bus existing = busRepository.findByRegistrationNumber(registrationNumber).orElse(null);
        if (existing != null) {
            return new BusResponse(existing.getId(), existing.getRegistrationNumber(), existing.getModel(),
                    existing.getBusType(), existing.getCapacity(), existing.isHasReservedSeats(),
                    existing.getGpsDeviceId(), existing.isActive());
        }
        return busService.create(userId, new BusRequest(
                registrationNumber, "Demo Coach", "AC_SEATER", capacity, true,
                "DEMO-GPS-" + registrationNumber, true));
    }

    private Driver ensureDriver(UUID operatorId, int index) {
        Driver existing = driverRepository.findByLicenseNumber(LICENSES[index]).orElse(null);
        if (existing != null) {
            return existing;
        }
        AppUser user = ensureUser(
                "demo.driver" + (index + 1) + "@smartbus.local",
                "Demo Driver " + (index + 1),
                Role.DRIVER);
        Instant now = Instant.now();
        Driver driver = new Driver();
        driver.setUserId(user.getId());
        driver.setOperatorId(operatorId);
        driver.setLicenseNumber(LICENSES[index]);
        driver.setJoiningDate(LocalDate.now());
        driver.setStatus("ACTIVE");
        driver.setCreatedAt(now);
        driver.setUpdatedAt(now);
        return driverRepository.saveAndFlush(driver);
    }

    private ScheduleResponse ensureSchedule(
            UUID userId,
            UUID operatorId,
            UUID routeId,
            UUID busId,
            LocalTime departureTime) {
        Schedule existing = scheduleRepository.findAllByOperatorId(operatorId).stream()
                .filter(schedule -> schedule.getRouteId().equals(routeId) && schedule.getBusId().equals(busId))
                .findFirst()
                .orElse(null);
        if (existing != null) {
            return new ScheduleResponse(existing.getId(), existing.getRouteId(), existing.getBusId(),
                    existing.getDepartureTime(), existing.getDurationMinutes(),
                    Arrays.asList(existing.getDaysOfWeek()), existing.getFareAmount(), existing.getCurrency(),
                    existing.getSeatLayoutCode(), existing.isActive());
        }
        return scheduleService.create(userId, new ScheduleRequest(
                routeId,
                busId,
                departureTime,
                90,
                List.of(0, 1, 2, 3, 4, 5, 6),
                new BigDecimal("25.00"),
                "INR",
                "STANDARD",
                true));
    }

    private Trip ensureTrip(UUID userId, UUID scheduleId, UUID driverId, LocalDate serviceDate) {
        Trip trip = tripRepository.findByScheduleIdAndServiceDate(scheduleId, serviceDate)
                .orElseGet(() -> {
                    TripResponse created = tripService.create(userId, new TripRequest(scheduleId, serviceDate, driverId));
                    return tripRepository.findById(created.id()).orElseThrow();
                });
        if (!"IN_PROGRESS".equals(trip.getStatus())) {
            trip.setStatus("IN_PROGRESS");
            trip.setActualDeparture(Instant.now());
            trip.setUpdatedAt(Instant.now());
            trip = tripRepository.saveAndFlush(trip);
        }
        return trip;
    }
}
