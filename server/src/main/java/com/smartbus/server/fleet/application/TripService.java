package com.smartbus.server.fleet.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.fleet.api.dto.SeatResponse;
import com.smartbus.server.fleet.api.dto.TripRequest;
import com.smartbus.server.fleet.api.dto.TripResponse;
import com.smartbus.server.fleet.api.dto.TripUpdateRequest;
import com.smartbus.server.fleet.domain.Bus;
import com.smartbus.server.fleet.domain.Schedule;
import com.smartbus.server.fleet.infrastructure.BusRepository;
import com.smartbus.server.fleet.infrastructure.ScheduleRepository;
import com.smartbus.server.identity.application.AuditService;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.domain.Driver;
import com.smartbus.server.identity.infrastructure.DriverRepository;
import com.smartbus.server.shared.validation.DateValidation;
import com.smartbus.server.trips.domain.SeatInventory;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.SeatInventoryRepository;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TripService {

    private final TripRepository tripRepository;
    private final ScheduleRepository scheduleRepository;
    private final BusRepository busRepository;
    private final DriverRepository driverRepository;
    private final SeatInventoryRepository seatInventoryRepository;
    private final OperatorContextService operatorContextService;
    private final FleetCleanupHelper fleetCleanupHelper;
    private final AuditService auditService;

    public TripService(
            TripRepository tripRepository,
            ScheduleRepository scheduleRepository,
            BusRepository busRepository,
            DriverRepository driverRepository,
            SeatInventoryRepository seatInventoryRepository,
            OperatorContextService operatorContextService,
            FleetCleanupHelper fleetCleanupHelper,
            AuditService auditService) {
        this.tripRepository = tripRepository;
        this.scheduleRepository = scheduleRepository;
        this.busRepository = busRepository;
        this.driverRepository = driverRepository;
        this.seatInventoryRepository = seatInventoryRepository;
        this.operatorContextService = operatorContextService;
        this.fleetCleanupHelper = fleetCleanupHelper;
        this.auditService = auditService;
    }

    @Transactional
    public TripResponse create(UUID userId, TripRequest request) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        DateValidation.validateTripServiceDate(request.serviceDate());
        Schedule schedule = scheduleRepository.findByIdAndOperatorId(request.scheduleId(), operator.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Schedule not found"));
        if (!schedule.isActive()) {
            throw new BusinessException(ErrorCode.CONFLICT, "Schedule is inactive");
        }

        Bus bus = busRepository.findByIdAndOperatorId(schedule.getBusId(), operator.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Bus not found"));
        if (!bus.isActive()) {
            throw new BusinessException(ErrorCode.CONFLICT, "Bus is inactive");
        }

        Driver driver = null;
        if (request.driverId() != null) {
            driver = driverRepository.findByIdAndOperatorId(request.driverId(), operator.getId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Driver not found"));
            if (!"ACTIVE".equals(driver.getStatus())) {
                throw new BusinessException(ErrorCode.CONFLICT, "Driver is not active");
            }
        }

        if (tripRepository.findByScheduleIdAndServiceDate(schedule.getId(), request.serviceDate()).isPresent()) {
            throw new BusinessException(ErrorCode.CONFLICT, "Trip already exists for this schedule and date");
        }

        Instant departure = request.serviceDate()
                .atTime(schedule.getDepartureTime())
                .toInstant(ZoneOffset.UTC);
        Instant arrival = departure.plusSeconds(schedule.getDurationMinutes() * 60L);
        Instant now = Instant.now();

        Trip trip = new Trip();
        trip.setScheduleId(schedule.getId());
        trip.setRouteId(schedule.getRouteId());
        trip.setBusId(bus.getId());
        trip.setDriverId(driver == null ? null : driver.getId());
        trip.setOperatorId(operator.getId());
        trip.setServiceDate(request.serviceDate());
        trip.setPlannedDeparture(departure);
        trip.setPlannedArrival(arrival);
        trip.setStatus("SCHEDULED");
        trip.setGpsStatus("NO_SIGNAL");
        trip.setCreatedAt(now);
        trip.setUpdatedAt(now);
        Trip saved = tripRepository.saveAndFlush(trip);

        String seatType = bus.getBusType().contains("SLEEPER") ? "SLEEPER" : "SEATER";
        List<SeatInventory> seats = IntStream.rangeClosed(1, bus.getCapacity())
                .mapToObj(number -> {
                    SeatInventory seat = new SeatInventory();
                    seat.setTripId(saved.getId());
                    seat.setSeatNumber(String.valueOf(number));
                    seat.setSeatType(seatType);
                    seat.setStatus("AVAILABLE");
                    return seat;
                })
                .toList();
        seatInventoryRepository.saveAll(seats);

        auditService.record(
                userId,
                "TRIP_CREATED",
                "TRIP",
                saved.getId(),
                Map.of("serviceDate", request.serviceDate().toString(), "seatCount", seats.size()),
                null);

        return toResponse(saved, seats.size());
    }

    @Transactional
    public TripResponse update(UUID userId, UUID tripId, TripUpdateRequest request) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        Trip trip = findTrip(operator.getId(), tripId);
        if (trip.getServiceDate() == null || !request.serviceDate().equals(trip.getServiceDate())) {
            DateValidation.validateTripServiceDate(request.serviceDate());
        }

        Schedule schedule = scheduleRepository.findByIdAndOperatorId(request.scheduleId(), operator.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Schedule not found"));
        boolean scheduleChanged = !schedule.getId().equals(trip.getScheduleId());
        if (scheduleChanged && !schedule.isActive()) {
            throw new BusinessException(ErrorCode.CONFLICT, "Schedule is inactive");
        }

        Bus bus = busRepository.findByIdAndOperatorId(schedule.getBusId(), operator.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Bus not found"));
        if (scheduleChanged && !bus.isActive()) {
            throw new BusinessException(ErrorCode.CONFLICT, "Bus is inactive");
        }

        Driver driver = null;
        if (request.driverId() != null) {
            driver = driverRepository.findByIdAndOperatorId(request.driverId(), operator.getId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Driver not found"));
            if (!"ACTIVE".equals(driver.getStatus())) {
                throw new BusinessException(ErrorCode.CONFLICT, "Driver is not active");
            }
        }

        tripRepository.findByScheduleIdAndServiceDate(schedule.getId(), request.serviceDate())
                .filter(existing -> !existing.getId().equals(tripId))
                .ifPresent(existing -> {
                    throw new BusinessException(ErrorCode.CONFLICT, "Trip already exists for this schedule and date");
                });

        Instant departure = request.serviceDate()
                .atTime(schedule.getDepartureTime())
                .toInstant(ZoneOffset.UTC);
        Instant arrival = departure.plusSeconds(schedule.getDurationMinutes() * 60L);

        trip.setScheduleId(schedule.getId());
        trip.setRouteId(schedule.getRouteId());
        trip.setBusId(bus.getId());
        trip.setDriverId(driver == null ? null : driver.getId());
        trip.setServiceDate(request.serviceDate());
        trip.setPlannedDeparture(departure);
        trip.setPlannedArrival(arrival);
        if (request.status() != null && !request.status().isBlank()) {
            trip.setStatus(request.status());
        }
        trip.setUpdatedAt(Instant.now());

        Trip saved = tripRepository.saveAndFlush(trip);
        auditService.record(
                userId,
                "TRIP_UPDATED",
                "TRIP",
                saved.getId(),
                Map.of("serviceDate", saved.getServiceDate().toString(), "status", saved.getStatus()),
                null);
        return toResponse(saved);
    }

    public List<TripResponse> list(UUID userId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        return tripRepository.findAllByOperatorIdOrderByPlannedDepartureDesc(operator.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    public TripResponse get(UUID userId, UUID tripId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        return toResponse(findTrip(operator.getId(), tripId));
    }

    public List<SeatResponse> seats(UUID userId, UUID tripId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        findTrip(operator.getId(), tripId);
        return seatInventoryRepository.findAllByTripIdOrderBySeatNumber(tripId).stream()
                .map(seat -> new SeatResponse(seat.getSeatNumber(), seat.getSeatType(), seat.getStatus()))
                .toList();
    }

    @Transactional
    public TripResponse cancel(UUID userId, UUID tripId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        Trip trip = findTrip(operator.getId(), tripId);
        if ("COMPLETED".equals(trip.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "Completed trip cannot be cancelled");
        }
        trip.setStatus("CANCELLED");
        trip.setUpdatedAt(Instant.now());
        Trip saved = tripRepository.save(trip);
        auditService.record(userId, "TRIP_CANCELLED", "TRIP", tripId, Map.of(), null);
        return toResponse(saved);
    }

    @Transactional
    public void delete(UUID userId, UUID tripId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        Trip trip = findTrip(operator.getId(), tripId);
        fleetCleanupHelper.deleteTrip(trip.getId());
        auditService.record(
                userId,
                "TRIP_DELETED",
                "TRIP",
                trip.getId(),
                Map.of("serviceDate", trip.getServiceDate().toString()),
                null);
    }

    private Trip findTrip(UUID operatorId, UUID tripId) {
        return tripRepository.findByIdAndOperatorId(tripId, operatorId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Trip not found"));
    }

    private TripResponse toResponse(Trip trip) {
        return toResponse(trip, seatInventoryRepository.countByTripId(trip.getId()));
    }

    private TripResponse toResponse(Trip trip, long seatCount) {
        return new TripResponse(
                trip.getId(),
                trip.getScheduleId(),
                trip.getRouteId(),
                trip.getBusId(),
                trip.getDriverId(),
                trip.getServiceDate(),
                trip.getPlannedDeparture(),
                trip.getPlannedArrival(),
                trip.getStatus(),
                trip.getGpsStatus(),
                seatCount);
    }
}
