package com.smartbus.server.tracking.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.fleet.domain.Route;
import com.smartbus.server.fleet.infrastructure.RouteRepository;
import com.smartbus.server.identity.application.AuditService;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.domain.Driver;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import com.smartbus.server.identity.infrastructure.DriverRepository;
import com.smartbus.server.notifications.application.NotificationService;
import com.smartbus.server.shared.validation.DateValidation;
import com.smartbus.server.tracking.api.dto.DriverGrievanceRequest;
import com.smartbus.server.tracking.api.dto.DriverGrievanceResponse;
import com.smartbus.server.tracking.api.dto.DriverGrievanceStatusRequest;
import com.smartbus.server.tracking.api.dto.DriverLeaveDecisionRequest;
import com.smartbus.server.tracking.api.dto.DriverLeaveRequestDto;
import com.smartbus.server.tracking.api.dto.DriverLeaveResponse;
import com.smartbus.server.tracking.domain.DriverGrievance;
import com.smartbus.server.tracking.domain.DriverLeaveRequest;
import com.smartbus.server.tracking.infrastructure.DriverGrievanceRepository;
import com.smartbus.server.tracking.infrastructure.DriverLeaveRequestRepository;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DriverPortalRequestService {

    private final DriverContextService driverContextService;
    private final OperatorContextService operatorContextService;
    private final DriverLeaveRequestRepository leaveRepository;
    private final DriverGrievanceRepository grievanceRepository;
    private final DriverRepository driverRepository;
    private final AppUserRepository appUserRepository;
    private final BusOperatorRepository busOperatorRepository;
    private final TripRepository tripRepository;
    private final RouteRepository routeRepository;
    private final NotificationService notificationService;
    private final AuditService auditService;

    public DriverPortalRequestService(
            DriverContextService driverContextService,
            OperatorContextService operatorContextService,
            DriverLeaveRequestRepository leaveRepository,
            DriverGrievanceRepository grievanceRepository,
            DriverRepository driverRepository,
            AppUserRepository appUserRepository,
            BusOperatorRepository busOperatorRepository,
            TripRepository tripRepository,
            RouteRepository routeRepository,
            NotificationService notificationService,
            AuditService auditService) {
        this.driverContextService = driverContextService;
        this.operatorContextService = operatorContextService;
        this.leaveRepository = leaveRepository;
        this.grievanceRepository = grievanceRepository;
        this.driverRepository = driverRepository;
        this.appUserRepository = appUserRepository;
        this.busOperatorRepository = busOperatorRepository;
        this.tripRepository = tripRepository;
        this.routeRepository = routeRepository;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    @Transactional
    public DriverLeaveResponse requestLeave(UUID userId, DriverLeaveRequestDto request) {
        Driver driver = driverContextService.requireDriver(userId);
        DateValidation.validateLeaveRange(request.startDate(), request.endDate());

        Instant now = Instant.now();
        DriverLeaveRequest leave = new DriverLeaveRequest();
        leave.setDriverId(driver.getId());
        leave.setOperatorId(driver.getOperatorId());
        leave.setStartDate(request.startDate());
        leave.setEndDate(request.endDate());
        leave.setReason(request.reason().trim());
        leave.setStatus("PENDING");
        leave.setCreatedAt(now);
        leave.setUpdatedAt(now);
        DriverLeaveRequest saved = leaveRepository.saveAndFlush(leave);

        AppUser driverUser = appUserRepository.findById(driver.getUserId()).orElse(null);
        String driverName = driverUser == null ? "A driver" : driverUser.getFullName();
        busOperatorRepository.findById(driver.getOperatorId()).ifPresent(operator ->
                notificationService.create(
                        operator.getUserId(),
                        null,
                        "DRIVER_LEAVE_REQUESTED",
                        "Driver leave request",
                        driverName + " requested leave from " + saved.getStartDate() + " to " + saved.getEndDate(),
                        Map.of("leaveId", saved.getId().toString(), "driverId", driver.getId().toString())));

        auditService.record(userId, "DRIVER_LEAVE_REQUESTED", "DRIVER_LEAVE_REQUEST", saved.getId(),
                Map.of("startDate", saved.getStartDate().toString(), "endDate", saved.getEndDate().toString()), null);
        return toLeaveResponse(saved, driver, driverUser);
    }

    @Transactional(readOnly = true)
    public List<DriverLeaveResponse> listDriverLeaves(UUID userId) {
        Driver driver = driverContextService.requireDriver(userId);
        AppUser driverUser = appUserRepository.findById(driver.getUserId()).orElse(null);
        return leaveRepository.findAllByDriverIdOrderByCreatedAtDesc(driver.getId()).stream()
                .map(leave -> toLeaveResponse(leave, driver, driverUser))
                .toList();
    }

    @Transactional
    public DriverLeaveResponse cancelDriverLeave(UUID userId, UUID leaveId) {
        Driver driver = driverContextService.requireDriver(userId);
        DriverLeaveRequest leave = leaveRepository.findByIdAndDriverId(leaveId, driver.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Leave request not found"));
        if (!"PENDING".equals(leave.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "Only pending leave requests can be cancelled");
        }
        leave.setStatus("CANCELLED");
        leave.setUpdatedAt(Instant.now());
        DriverLeaveRequest saved = leaveRepository.saveAndFlush(leave);
        AppUser driverUser = appUserRepository.findById(driver.getUserId()).orElse(null);
        auditService.record(userId, "DRIVER_LEAVE_CANCELLED", "DRIVER_LEAVE_REQUEST", saved.getId(), Map.of(), null);
        return toLeaveResponse(saved, driver, driverUser);
    }

    @Transactional(readOnly = true)
    public List<DriverLeaveResponse> listOperatorLeaves(UUID operatorUserId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(operatorUserId);
        List<DriverLeaveRequest> leaves = leaveRepository.findAllByOperatorIdOrderByCreatedAtDesc(operator.getId());
        Map<UUID, Driver> drivers = loadDrivers(leaves.stream().map(DriverLeaveRequest::getDriverId).toList());
        Map<UUID, AppUser> users = loadUsers(drivers);
        return leaves.stream()
                .map(leave -> {
                    Driver driver = drivers.get(leave.getDriverId());
                    AppUser user = driver == null ? null : users.get(driver.getUserId());
                    return toLeaveResponse(leave, driver, user);
                })
                .toList();
    }

    @Transactional
    public DriverLeaveResponse decideLeave(UUID operatorUserId, UUID leaveId, DriverLeaveDecisionRequest request) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(operatorUserId);
        DriverLeaveRequest leave = leaveRepository.findByIdAndOperatorId(leaveId, operator.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Leave request not found"));
        if (!"PENDING".equals(leave.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "Leave request has already been processed");
        }

        Instant now = Instant.now();
        leave.setStatus(request.status());
        leave.setOperatorNote(normalizeOptional(request.note()));
        leave.setReviewedBy(operatorUserId);
        leave.setReviewedAt(now);
        leave.setUpdatedAt(now);
        DriverLeaveRequest saved = leaveRepository.saveAndFlush(leave);

        Driver driver = driverRepository.findById(saved.getDriverId()).orElse(null);
        AppUser driverUser = driver == null ? null : appUserRepository.findById(driver.getUserId()).orElse(null);
        if (driver != null) {
            notificationService.create(
                    driver.getUserId(),
                    null,
                    "DRIVER_LEAVE_DECIDED",
                    "Leave request " + saved.getStatus().toLowerCase(),
                    "Your leave request (" + saved.getStartDate() + " to " + saved.getEndDate() + ") was "
                            + saved.getStatus().toLowerCase()
                            + (saved.getOperatorNote() == null ? "." : ": " + saved.getOperatorNote()),
                    Map.of("leaveId", saved.getId().toString(), "status", saved.getStatus()));
        }

        auditService.record(operatorUserId, "DRIVER_LEAVE_DECIDED", "DRIVER_LEAVE_REQUEST", saved.getId(),
                Map.of("status", saved.getStatus()), null);
        return toLeaveResponse(saved, driver, driverUser);
    }

    @Transactional
    public DriverGrievanceResponse submitGrievance(UUID userId, DriverGrievanceRequest request) {
        Driver driver = driverContextService.requireDriver(userId);
        Trip trip = tripRepository.findByIdAndDriverId(request.tripId(), driver.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Trip is not assigned to this driver"));

        Instant now = Instant.now();
        DriverGrievance grievance = new DriverGrievance();
        grievance.setDriverId(driver.getId());
        grievance.setOperatorId(driver.getOperatorId());
        grievance.setTripId(trip.getId());
        grievance.setCategory(request.category());
        grievance.setSubject(request.subject().trim());
        grievance.setDescription(request.description().trim());
        grievance.setStatus("OPEN");
        grievance.setCreatedAt(now);
        grievance.setUpdatedAt(now);
        DriverGrievance saved = grievanceRepository.saveAndFlush(grievance);

        AppUser driverUser = appUserRepository.findById(driver.getUserId()).orElse(null);
        Route route = routeRepository.findById(trip.getRouteId()).orElse(null);
        String driverName = driverUser == null ? "A driver" : driverUser.getFullName();
        busOperatorRepository.findById(driver.getOperatorId()).ifPresent(operator ->
                notificationService.create(
                        operator.getUserId(),
                        trip.getId(),
                        "DRIVER_GRIEVANCE_SUBMITTED",
                        "Trip grievance: " + saved.getSubject(),
                        driverName + " reported a " + saved.getCategory().replace('_', ' ').toLowerCase()
                                + " issue for " + (route == null ? "trip" : route.getCode())
                                + " on " + trip.getServiceDate(),
                        Map.of("grievanceId", saved.getId().toString(), "tripId", trip.getId().toString())));

        auditService.record(userId, "DRIVER_GRIEVANCE_SUBMITTED", "DRIVER_GRIEVANCE", saved.getId(),
                Map.of("tripId", trip.getId().toString(), "category", saved.getCategory()), null);
        return toGrievanceResponse(saved, driver, driverUser, trip, route);
    }

    @Transactional(readOnly = true)
    public List<DriverGrievanceResponse> listDriverGrievances(UUID userId) {
        Driver driver = driverContextService.requireDriver(userId);
        AppUser driverUser = appUserRepository.findById(driver.getUserId()).orElse(null);
        List<DriverGrievance> grievances = grievanceRepository.findAllByDriverIdOrderByCreatedAtDesc(driver.getId());
        Map<UUID, Trip> trips = loadTrips(grievances);
        Map<UUID, Route> routes = loadRoutes(trips);
        return grievances.stream()
                .map(g -> {
                    Trip trip = trips.get(g.getTripId());
                    Route route = trip == null ? null : routes.get(trip.getRouteId());
                    return toGrievanceResponse(g, driver, driverUser, trip, route);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DriverGrievanceResponse> listOperatorGrievances(UUID operatorUserId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(operatorUserId);
        List<DriverGrievance> grievances = grievanceRepository.findAllByOperatorIdOrderByCreatedAtDesc(operator.getId());
        Map<UUID, Driver> drivers = loadDrivers(grievances.stream().map(DriverGrievance::getDriverId).toList());
        Map<UUID, AppUser> users = loadUsers(drivers);
        Map<UUID, Trip> trips = loadTrips(grievances);
        Map<UUID, Route> routes = loadRoutes(trips);
        return grievances.stream()
                .map(g -> {
                    Driver driver = drivers.get(g.getDriverId());
                    AppUser user = driver == null ? null : users.get(driver.getUserId());
                    Trip trip = trips.get(g.getTripId());
                    Route route = trip == null ? null : routes.get(trip.getRouteId());
                    return toGrievanceResponse(g, driver, user, trip, route);
                })
                .toList();
    }

    @Transactional
    public DriverGrievanceResponse updateGrievanceStatus(
            UUID operatorUserId,
            UUID grievanceId,
            DriverGrievanceStatusRequest request) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(operatorUserId);
        DriverGrievance grievance = grievanceRepository.findByIdAndOperatorId(grievanceId, operator.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Grievance not found"));

        Instant now = Instant.now();
        grievance.setStatus(request.status());
        if (request.note() != null) {
            grievance.setResolutionNote(normalizeOptional(request.note()));
        }
        if ("RESOLVED".equals(request.status())) {
            grievance.setResolvedBy(operatorUserId);
            grievance.setResolvedAt(now);
        }
        grievance.setUpdatedAt(now);
        DriverGrievance saved = grievanceRepository.saveAndFlush(grievance);

        Driver driver = driverRepository.findById(saved.getDriverId()).orElse(null);
        AppUser driverUser = driver == null ? null : appUserRepository.findById(driver.getUserId()).orElse(null);
        Trip trip = tripRepository.findById(saved.getTripId()).orElse(null);
        Route route = trip == null ? null : routeRepository.findById(trip.getRouteId()).orElse(null);
        if (driver != null) {
            notificationService.create(
                    driver.getUserId(),
                    saved.getTripId(),
                    "DRIVER_GRIEVANCE_UPDATED",
                    "Grievance " + saved.getStatus().replace('_', ' ').toLowerCase(),
                    "Your trip grievance \"" + saved.getSubject() + "\" is now "
                            + saved.getStatus().replace('_', ' ').toLowerCase()
                            + (saved.getResolutionNote() == null ? "." : ": " + saved.getResolutionNote()),
                    Map.of("grievanceId", saved.getId().toString(), "status", saved.getStatus()));
        }

        auditService.record(operatorUserId, "DRIVER_GRIEVANCE_UPDATED", "DRIVER_GRIEVANCE", saved.getId(),
                Map.of("status", saved.getStatus()), null);
        return toGrievanceResponse(saved, driver, driverUser, trip, route);
    }

    private Map<UUID, Driver> loadDrivers(List<UUID> driverIds) {
        return driverRepository.findAllById(driverIds).stream()
                .collect(Collectors.toMap(Driver::getId, Function.identity()));
    }

    private Map<UUID, AppUser> loadUsers(Map<UUID, Driver> drivers) {
        return appUserRepository.findAllById(drivers.values().stream().map(Driver::getUserId).toList()).stream()
                .collect(Collectors.toMap(AppUser::getId, Function.identity()));
    }

    private Map<UUID, Trip> loadTrips(List<DriverGrievance> grievances) {
        return tripRepository.findAllById(grievances.stream().map(DriverGrievance::getTripId).toList()).stream()
                .collect(Collectors.toMap(Trip::getId, Function.identity()));
    }

    private Map<UUID, Route> loadRoutes(Map<UUID, Trip> trips) {
        return routeRepository.findAllById(trips.values().stream().map(Trip::getRouteId).toList()).stream()
                .collect(Collectors.toMap(Route::getId, Function.identity()));
    }

    private String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private DriverLeaveResponse toLeaveResponse(DriverLeaveRequest leave, Driver driver, AppUser user) {
        return new DriverLeaveResponse(
                leave.getId(),
                leave.getDriverId(),
                user == null ? null : user.getFullName(),
                user == null ? null : user.getEmail(),
                driver == null ? null : driver.getLicenseNumber(),
                leave.getStartDate(),
                leave.getEndDate(),
                leave.getReason(),
                leave.getStatus(),
                leave.getOperatorNote(),
                leave.getReviewedAt(),
                leave.getCreatedAt());
    }

    private DriverGrievanceResponse toGrievanceResponse(
            DriverGrievance grievance,
            Driver driver,
            AppUser user,
            Trip trip,
            Route route) {
        return new DriverGrievanceResponse(
                grievance.getId(),
                grievance.getDriverId(),
                user == null ? null : user.getFullName(),
                user == null ? null : user.getEmail(),
                grievance.getTripId(),
                route == null ? null : route.getCode(),
                route == null ? null : route.getName(),
                trip == null ? null : trip.getServiceDate(),
                grievance.getCategory(),
                grievance.getSubject(),
                grievance.getDescription(),
                grievance.getStatus(),
                grievance.getResolutionNote(),
                grievance.getResolvedAt(),
                grievance.getCreatedAt());
    }
}
