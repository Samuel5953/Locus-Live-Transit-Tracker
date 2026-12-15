package com.smartbus.server.trips.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.booking.domain.Booking;
import com.smartbus.server.booking.infrastructure.BookingRepository;
import com.smartbus.server.fleet.infrastructure.RouteRepository;
import com.smartbus.server.identity.application.AuditService;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.infrastructure.DriverRepository;
import com.smartbus.server.notifications.application.NotificationService;
import com.smartbus.server.shared.validation.DateValidation;
import com.smartbus.server.trips.api.dto.DisruptionRequest;
import com.smartbus.server.trips.api.dto.DisruptionResponse;
import com.smartbus.server.trips.domain.ServiceDisruption;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.ServiceDisruptionRepository;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DisruptionService {

    private static final List<String> LIVE_STATUSES = List.of("SCHEDULED", "IN_PROGRESS");
    private static final List<String> TYPES = List.of(
            "DELAY", "BREAKDOWN", "ROUTE_CHANGE", "SKIPPED_STOP", "CANCELLATION");
    private static final List<String> SEVERITIES = List.of("LOW", "MEDIUM", "HIGH");

    private final ServiceDisruptionRepository disruptionRepository;
    private final TripRepository tripRepository;
    private final RouteRepository routeRepository;
    private final BookingRepository bookingRepository;
    private final DriverRepository driverRepository;
    private final OperatorContextService operatorContextService;
    private final NotificationService notificationService;
    private final AuditService auditService;

    public DisruptionService(
            ServiceDisruptionRepository disruptionRepository,
            TripRepository tripRepository,
            RouteRepository routeRepository,
            BookingRepository bookingRepository,
            DriverRepository driverRepository,
            OperatorContextService operatorContextService,
            NotificationService notificationService,
            AuditService auditService) {
        this.disruptionRepository = disruptionRepository;
        this.tripRepository = tripRepository;
        this.routeRepository = routeRepository;
        this.bookingRepository = bookingRepository;
        this.driverRepository = driverRepository;
        this.operatorContextService = operatorContextService;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    @Transactional
    public DisruptionResponse create(UUID userId, DisruptionRequest request) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        ResolvedTarget target = validateAndResolveTarget(operator.getId(), request);
        if (target.trip() != null
                && target.trip().getServiceDate() != null
                && target.trip().getServiceDate().isBefore(LocalDate.now(ZoneOffset.UTC))) {
            throw new BusinessException(ErrorCode.CONFLICT, "Cannot create a disruption for a past trip");
        }

        Instant now = Instant.now();
        ServiceDisruption disruption = new ServiceDisruption();
        disruption.setOperatorId(operator.getId());
        disruption.setTripId(target.trip() == null ? null : target.trip().getId());
        disruption.setRouteId(target.routeId());
        disruption.setType(request.type());
        disruption.setSeverity(resolveSeverity(request.severity()));
        disruption.setDescription(request.description());
        disruption.setReportedBy(userId);
        disruption.setStartsAt(request.startsAt() == null ? now : request.startsAt());
        disruption.setEndsAt(request.endsAt());
        disruption.setActive(true);
        disruption.setCreatedAt(now);
        disruptionRepository.saveAndFlush(disruption);

        fanOut(disruption, target.trip());
        auditService.record(userId, "DISRUPTION_CREATED", "SERVICE_DISRUPTION", disruption.getId(),
                Map.of("type", disruption.getType(), "severity", disruption.getSeverity()), null);
        return toResponse(disruption);
    }

    @Transactional
    public DisruptionResponse update(UUID userId, UUID disruptionId, DisruptionRequest request) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        ServiceDisruption disruption = disruptionRepository
                .findByIdAndOperatorId(disruptionId, operator.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Disruption not found"));
        ResolvedTarget target = validateAndResolveTarget(operator.getId(), request);

        disruption.setTripId(target.trip() == null ? null : target.trip().getId());
        disruption.setRouteId(target.routeId());
        disruption.setType(request.type());
        disruption.setSeverity(resolveSeverity(request.severity()));
        disruption.setDescription(request.description());
        if (request.startsAt() != null) {
            disruption.setStartsAt(request.startsAt());
        }
        if (request.endsAt() != null) {
            disruption.setEndsAt(request.endsAt());
        }
        disruptionRepository.saveAndFlush(disruption);
        auditService.record(userId, "DISRUPTION_UPDATED", "SERVICE_DISRUPTION", disruption.getId(),
                Map.of("type", disruption.getType(), "severity", disruption.getSeverity()), null);
        return toResponse(disruption);
    }

    @Transactional(readOnly = true)
    public List<DisruptionResponse> listForOperator(UUID userId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        return disruptionRepository.findAllByOperatorIdOrderByCreatedAtDesc(operator.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public DisruptionResponse resolve(UUID userId, UUID disruptionId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        ServiceDisruption disruption = disruptionRepository
                .findByIdAndOperatorId(disruptionId, operator.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Disruption not found"));
        disruption.setActive(false);
        if (disruption.getEndsAt() == null || disruption.getEndsAt().isAfter(Instant.now())) {
            disruption.setEndsAt(Instant.now());
        }
        disruptionRepository.save(disruption);
        auditService.record(userId, "DISRUPTION_RESOLVED", "SERVICE_DISRUPTION", disruption.getId(),
                Map.of(), null);
        return toResponse(disruption);
    }

    @Transactional
    public void delete(UUID userId, UUID disruptionId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        ServiceDisruption disruption = disruptionRepository
                .findByIdAndOperatorId(disruptionId, operator.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Disruption not found"));
        disruptionRepository.delete(disruption);
        auditService.record(userId, "DISRUPTION_DELETED", "SERVICE_DISRUPTION", disruption.getId(),
                Map.of("type", disruption.getType()), null);
    }

    @Transactional(readOnly = true)
    public List<DisruptionResponse> listActive(UUID routeId, UUID tripId) {
        List<ServiceDisruption> disruptions;
        if (tripId != null) {
            disruptions = disruptionRepository.findAllByActiveTrueAndTripIdOrderByCreatedAtDesc(tripId);
        } else if (routeId != null) {
            disruptions = disruptionRepository.findAllByActiveTrueAndRouteIdOrderByCreatedAtDesc(routeId);
        } else {
            disruptions = disruptionRepository.findAllByActiveTrueOrderByCreatedAtDesc();
        }
        return disruptions.stream().map(this::toResponse).toList();
    }

    private void fanOut(ServiceDisruption disruption, Trip trip) {
        List<Trip> affected = new ArrayList<>();
        if (trip != null) {
            affected.add(trip);
        } else {
            affected.addAll(tripRepository.findAllByRouteIdAndStatusIn(disruption.getRouteId(), LIVE_STATUSES));
        }
        String title = disruption.getSeverity() + " service disruption";
        String body = disruption.getDescription() == null || disruption.getDescription().isBlank()
                ? "A " + disruption.getType() + " disruption may affect your journey."
                : disruption.getDescription();
        Set<UUID> notified = new HashSet<>();
        for (Trip affectedTrip : affected) {
            for (Booking booking : bookingRepository.findAllByTripIdAndStatus(affectedTrip.getId(), "CONFIRMED")) {
                if (notified.add(booking.getUserId())) {
                    notificationService.create(
                            booking.getUserId(),
                            affectedTrip.getId(),
                            "SERVICE_DISRUPTION",
                            title,
                            body,
                            Map.of(
                                    "disruptionId", disruption.getId().toString(),
                                    "tripId", affectedTrip.getId().toString()));
                }
            }
            if (affectedTrip.getDriverId() != null) {
                driverRepository.findById(affectedTrip.getDriverId()).ifPresent(driver -> {
                    if (driver.getUserId() != null && notified.add(driver.getUserId())) {
                        notificationService.create(
                                driver.getUserId(),
                                affectedTrip.getId(),
                                "SERVICE_DISRUPTION",
                                title,
                                body,
                                Map.of(
                                        "disruptionId", disruption.getId().toString(),
                                        "tripId", affectedTrip.getId().toString()));
                    }
                });
            }
        }
    }

    private ResolvedTarget validateAndResolveTarget(UUID operatorId, DisruptionRequest request) {
        if (request.tripId() == null && request.routeId() == null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "tripId or routeId is required");
        }
        if (!TYPES.contains(request.type())) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Unsupported disruption type");
        }
        if (request.severity() != null && !request.severity().isBlank()
                && !SEVERITIES.contains(request.severity())) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Unsupported disruption severity");
        }
        DateValidation.validateDisruptionWindow(request.startsAt(), request.endsAt());

        Trip trip = null;
        UUID routeId = request.routeId();
        if (request.tripId() != null) {
            trip = tripRepository.findByIdAndOperatorId(request.tripId(), operatorId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Trip not found"));
            routeId = trip.getRouteId();
        } else {
            routeRepository.findByIdAndOperatorId(request.routeId(), operatorId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Route not found"));
        }
        return new ResolvedTarget(trip, routeId);
    }

    private String resolveSeverity(String severity) {
        return severity == null || severity.isBlank() ? "MEDIUM" : severity;
    }

    private record ResolvedTarget(Trip trip, UUID routeId) {
    }

    private DisruptionResponse toResponse(ServiceDisruption disruption) {
        return new DisruptionResponse(
                disruption.getId(),
                disruption.getOperatorId(),
                disruption.getTripId(),
                disruption.getRouteId(),
                disruption.getType(),
                disruption.getSeverity(),
                disruption.getDescription(),
                disruption.getStartsAt(),
                disruption.getEndsAt(),
                disruption.isActive(),
                disruption.getCreatedAt());
    }
}
