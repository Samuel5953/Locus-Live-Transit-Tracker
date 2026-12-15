package com.smartbus.server.fleet.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.fleet.api.dto.ScheduleRequest;
import com.smartbus.server.fleet.api.dto.ScheduleResponse;
import com.smartbus.server.fleet.domain.Bus;
import com.smartbus.server.fleet.domain.Route;
import com.smartbus.server.fleet.domain.Schedule;
import com.smartbus.server.fleet.infrastructure.BusRepository;
import com.smartbus.server.fleet.infrastructure.RouteRepository;
import com.smartbus.server.fleet.infrastructure.ScheduleRepository;
import com.smartbus.server.identity.application.AuditService;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.BusOperator;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ScheduleService {

    private final ScheduleRepository scheduleRepository;
    private final RouteRepository routeRepository;
    private final BusRepository busRepository;
    private final OperatorContextService operatorContextService;
    private final FleetCleanupHelper fleetCleanupHelper;
    private final AuditService auditService;

    public ScheduleService(
            ScheduleRepository scheduleRepository,
            RouteRepository routeRepository,
            BusRepository busRepository,
            OperatorContextService operatorContextService,
            FleetCleanupHelper fleetCleanupHelper,
            AuditService auditService) {
        this.scheduleRepository = scheduleRepository;
        this.routeRepository = routeRepository;
        this.busRepository = busRepository;
        this.operatorContextService = operatorContextService;
        this.fleetCleanupHelper = fleetCleanupHelper;
        this.auditService = auditService;
    }

    @Transactional
    public ScheduleResponse create(UUID userId, ScheduleRequest request) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        Route route = requireRoute(operator.getId(), request.routeId());
        Bus bus = requireBus(operator.getId(), request.busId());
        validateDays(request.daysOfWeek());

        Instant now = Instant.now();
        Schedule schedule = new Schedule();
        schedule.setOperatorId(operator.getId());
        schedule.setRouteId(route.getId());
        schedule.setBusId(bus.getId());
        schedule.setDepartureTime(request.departureTime());
        schedule.setDurationMinutes(request.durationMinutes());
        schedule.setDaysOfWeek(request.daysOfWeek().toArray(Integer[]::new));
        schedule.setFareAmount(request.fareAmount());
        schedule.setCurrency(currency(request.currency()));
        schedule.setSeatLayoutCode(request.seatLayoutCode());
        schedule.setActive(request.active() == null || request.active());
        schedule.setCreatedAt(now);
        schedule.setUpdatedAt(now);
        return toResponse(scheduleRepository.saveAndFlush(schedule));
    }

    public List<ScheduleResponse> list(UUID userId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        return scheduleRepository.findAllByOperatorId(operator.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    public ScheduleResponse get(UUID userId, UUID scheduleId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        return toResponse(findSchedule(operator.getId(), scheduleId));
    }

    @Transactional
    public ScheduleResponse update(UUID userId, UUID scheduleId, ScheduleRequest request) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        Schedule schedule = findSchedule(operator.getId(), scheduleId);
        Route route = requireRoute(operator.getId(), request.routeId());
        Bus bus = requireBus(operator.getId(), request.busId());
        validateDays(request.daysOfWeek());

        schedule.setRouteId(route.getId());
        schedule.setBusId(bus.getId());
        schedule.setDepartureTime(request.departureTime());
        schedule.setDurationMinutes(request.durationMinutes());
        schedule.setDaysOfWeek(request.daysOfWeek().toArray(Integer[]::new));
        schedule.setFareAmount(request.fareAmount());
        schedule.setCurrency(currency(request.currency()));
        schedule.setSeatLayoutCode(request.seatLayoutCode());
        schedule.setActive(request.active() == null || request.active());
        schedule.setUpdatedAt(Instant.now());
        return toResponse(scheduleRepository.saveAndFlush(schedule));
    }

    @Transactional
    public void delete(UUID userId, UUID scheduleId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        Schedule schedule = findSchedule(operator.getId(), scheduleId);
        fleetCleanupHelper.deleteSchedule(schedule.getId());
        auditService.record(
                userId,
                "SCHEDULE_DELETED",
                "SCHEDULE",
                schedule.getId(),
                Map.of("routeId", schedule.getRouteId().toString()),
                null);
    }

    private Route requireRoute(UUID operatorId, UUID routeId) {
        Route route = routeRepository.findByIdAndOperatorId(routeId, operatorId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Route not found"));
        if (!route.isActive()) {
            throw new BusinessException(ErrorCode.CONFLICT, "Route is inactive");
        }
        return route;
    }

    private Bus requireBus(UUID operatorId, UUID busId) {
        Bus bus = busRepository.findByIdAndOperatorId(busId, operatorId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Bus not found"));
        if (!bus.isActive()) {
            throw new BusinessException(ErrorCode.CONFLICT, "Bus is inactive");
        }
        return bus;
    }

    private void validateDays(List<Integer> days) {
        Set<Integer> unique = new HashSet<>();
        for (Integer day : days) {
            if (day < 0 || day > 6 || !unique.add(day)) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                        "Days of week must be unique values from 0 to 6");
            }
        }
    }

    private String currency(String currency) {
        return currency == null ? "INR" : currency.toUpperCase(Locale.ROOT);
    }

    private Schedule findSchedule(UUID operatorId, UUID scheduleId) {
        return scheduleRepository.findByIdAndOperatorId(scheduleId, operatorId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Schedule not found"));
    }

    private ScheduleResponse toResponse(Schedule schedule) {
        return new ScheduleResponse(
                schedule.getId(),
                schedule.getRouteId(),
                schedule.getBusId(),
                schedule.getDepartureTime(),
                schedule.getDurationMinutes(),
                Arrays.asList(schedule.getDaysOfWeek()),
                schedule.getFareAmount(),
                schedule.getCurrency(),
                schedule.getSeatLayoutCode(),
                schedule.isActive());
    }
}
