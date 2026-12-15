package com.smartbus.server.fleet.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.fleet.api.dto.BusStopRequest;
import com.smartbus.server.fleet.api.dto.BusStopResponse;
import com.smartbus.server.fleet.domain.BusStop;
import com.smartbus.server.fleet.infrastructure.BusStopRepository;
import com.smartbus.server.identity.application.AuditService;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.BusOperator;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BusStopService {

    private final BusStopRepository busStopRepository;
    private final OperatorContextService operatorContextService;
    private final FleetCleanupHelper fleetCleanupHelper;
    private final AuditService auditService;

    public BusStopService(
            BusStopRepository busStopRepository,
            OperatorContextService operatorContextService,
            FleetCleanupHelper fleetCleanupHelper,
            AuditService auditService) {
        this.busStopRepository = busStopRepository;
        this.operatorContextService = operatorContextService;
        this.fleetCleanupHelper = fleetCleanupHelper;
        this.auditService = auditService;
    }

    @Transactional
    public BusStopResponse create(UUID userId, BusStopRequest request) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        if (busStopRepository.findByOperatorIdAndCode(operator.getId(), request.code()).isPresent()) {
            throw new BusinessException(ErrorCode.CONFLICT, "Stop code already exists");
        }

        Instant now = Instant.now();
        BusStop stop = new BusStop();
        stop.setOperatorId(operator.getId());
        apply(stop, request);
        stop.setCreatedAt(now);
        stop.setUpdatedAt(now);
        return toResponse(busStopRepository.saveAndFlush(stop));
    }

    public List<BusStopResponse> list(UUID userId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        return busStopRepository.findAllByOperatorId(operator.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    public BusStopResponse get(UUID userId, UUID stopId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        return toResponse(findStop(operator.getId(), stopId));
    }

    @Transactional
    public BusStopResponse update(UUID userId, UUID stopId, BusStopRequest request) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        BusStop stop = findStop(operator.getId(), stopId);
        busStopRepository.findByOperatorIdAndCode(operator.getId(), request.code())
                .filter(existing -> !existing.getId().equals(stopId))
                .ifPresent(existing -> {
                    throw new BusinessException(ErrorCode.CONFLICT, "Stop code already exists");
                });
        apply(stop, request);
        stop.setUpdatedAt(Instant.now());
        return toResponse(busStopRepository.saveAndFlush(stop));
    }

    @Transactional
    public void delete(UUID userId, UUID stopId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        BusStop stop = findStop(operator.getId(), stopId);
        fleetCleanupHelper.deleteStop(operator.getId(), stop.getId());
        auditService.record(
                userId,
                "STOP_DELETED",
                "BUS_STOP",
                stop.getId(),
                Map.of("code", stop.getCode()),
                null);
    }

    private void apply(BusStop stop, BusStopRequest request) {
        stop.setCode(request.code().trim());
        stop.setName(request.name().trim());
        stop.setAddress(request.address());
        stop.setLatitude(request.latitude());
        stop.setLongitude(request.longitude());
        stop.setActive(request.active() == null || request.active());
    }

    private BusStop findStop(UUID operatorId, UUID stopId) {
        return busStopRepository.findByIdAndOperatorId(stopId, operatorId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Stop not found"));
    }

    private BusStopResponse toResponse(BusStop stop) {
        return new BusStopResponse(
                stop.getId(),
                stop.getCode(),
                stop.getName(),
                stop.getAddress(),
                stop.getLatitude(),
                stop.getLongitude(),
                stop.isActive());
    }
}
