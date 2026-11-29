package com.smartbus.server.tracking.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.fleet.domain.Bus;
import com.smartbus.server.fleet.domain.Route;
import com.smartbus.server.fleet.infrastructure.BusRepository;
import com.smartbus.server.fleet.infrastructure.RouteRepository;
import com.smartbus.server.identity.application.AuditService;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.domain.Driver;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import com.smartbus.server.tracking.api.dto.DriverProfileResponse;
import com.smartbus.server.tracking.api.dto.DriverTripResponse;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.SeatInventoryRepository;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DriverTripService {

    private final DriverContextService driverContextService;
    private final TripRepository tripRepository;
    private final RouteRepository routeRepository;
    private final BusRepository busRepository;
    private final SeatInventoryRepository seatInventoryRepository;
    private final AppUserRepository appUserRepository;
    private final BusOperatorRepository busOperatorRepository;
    private final TrackingService trackingService;
    private final AuditService auditService;

    public DriverTripService(
            DriverContextService driverContextService,
            TripRepository tripRepository,
            RouteRepository routeRepository,
            BusRepository busRepository,
            SeatInventoryRepository seatInventoryRepository,
            AppUserRepository appUserRepository,
            BusOperatorRepository busOperatorRepository,
            TrackingService trackingService,
            AuditService auditService) {
        this.driverContextService = driverContextService;
        this.tripRepository = tripRepository;
        this.routeRepository = routeRepository;
        this.busRepository = busRepository;
        this.seatInventoryRepository = seatInventoryRepository;
        this.appUserRepository = appUserRepository;
        this.busOperatorRepository = busOperatorRepository;
        this.trackingService = trackingService;
        this.auditService = auditService;
    }

    public DriverProfileResponse profile(UUID userId) {
        Driver driver = driverContextService.requireDriver(userId);
        AppUser user = appUserRepository.findById(driver.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Driver user not found"));
        BusOperator operator = busOperatorRepository.findById(driver.getOperatorId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Operator not found"));
        return new DriverProfileResponse(
                driver.getId(),
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                driver.getLicenseNumber(),
                operator.getId(),
                operator.getCompanyName(),
                driver.getStatus());
    }

    public List<DriverTripResponse> trips(UUID userId) {
        Driver driver = driverContextService.requireDriver(userId);
        return tripRepository.findAllByDriverIdOrderByPlannedDepartureDesc(driver.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    public DriverTripResponse trip(UUID userId, UUID tripId) {
        Driver driver = driverContextService.requireDriver(userId);
        return toResponse(findTrip(driver.getId(), tripId));
    }

    @Transactional
    public DriverTripResponse start(UUID userId, UUID tripId) {
        Driver driver = driverContextService.requireDriver(userId);
        Trip trip = findTrip(driver.getId(), tripId);
        if ("COMPLETED".equals(trip.getStatus()) || "CANCELLED".equals(trip.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "Trip cannot be started");
        }
        if (!"IN_PROGRESS".equals(trip.getStatus())) {
            Instant now = Instant.now();
            trip.setStatus("IN_PROGRESS");
            trip.setActualDeparture(now);
            trip.setUpdatedAt(now);
            trip = tripRepository.saveAndFlush(trip);
            auditService.record(userId, "TRIP_STARTED", "TRIP", tripId, Map.of(), null);
        }
        trackingService.publishTripUpdate(trip);
        return toResponse(trip);
    }

    @Transactional
    public DriverTripResponse complete(UUID userId, UUID tripId) {
        Driver driver = driverContextService.requireDriver(userId);
        Trip trip = findTrip(driver.getId(), tripId);
        if ("CANCELLED".equals(trip.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "Trip is cancelled");
        }
        if ("SCHEDULED".equals(trip.getStatus())) {
            throw new BusinessException(ErrorCode.TRIP_NOT_ACTIVE, "Start the trip before completing it");
        }
        if (!"COMPLETED".equals(trip.getStatus())) {
            Instant now = Instant.now();
            trip.setStatus("COMPLETED");
            trip.setActualArrival(now);
            trip.setUpdatedAt(now);
            trip = tripRepository.saveAndFlush(trip);
            auditService.record(userId, "TRIP_COMPLETED", "TRIP", tripId, Map.of(), null);
        }
        trackingService.publishTripUpdate(trip);
        return toResponse(trip);
    }

    private Trip findTrip(UUID driverId, UUID tripId) {
        return tripRepository.findByIdAndDriverId(tripId, driverId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Trip not found"));
    }

    private DriverTripResponse toResponse(Trip trip) {
        Route route = routeRepository.findById(trip.getRouteId()).orElse(null);
        Bus bus = busRepository.findById(trip.getBusId()).orElse(null);
        return new DriverTripResponse(
                trip.getId(),
                trip.getScheduleId(),
                trip.getRouteId(),
                route == null ? null : route.getCode(),
                route == null ? null : route.getName(),
                trip.getBusId(),
                bus == null ? null : bus.getRegistrationNumber(),
                trip.getDriverId(),
                trip.getServiceDate(),
                trip.getPlannedDeparture(),
                trip.getPlannedArrival(),
                trip.getActualDeparture(),
                trip.getActualArrival(),
                trip.getStatus(),
                trip.getGpsStatus(),
                trip.getCurrentLatitude(),
                trip.getCurrentLongitude(),
                trip.getLastLocationAt(),
                seatInventoryRepository.countByTripId(trip.getId()));
    }
}
