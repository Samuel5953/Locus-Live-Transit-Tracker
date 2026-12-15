package com.smartbus.server.fleet.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.fleet.api.dto.BusRequest;
import com.smartbus.server.fleet.api.dto.BusResponse;
import com.smartbus.server.fleet.domain.Bus;
import com.smartbus.server.fleet.infrastructure.BusRepository;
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
public class BusService {

    private final BusRepository busRepository;
    private final OperatorContextService operatorContextService;
    private final FleetCleanupHelper fleetCleanupHelper;
    private final AuditService auditService;

    public BusService(
            BusRepository busRepository,
            OperatorContextService operatorContextService,
            FleetCleanupHelper fleetCleanupHelper,
            AuditService auditService) {
        this.busRepository = busRepository;
        this.operatorContextService = operatorContextService;
        this.fleetCleanupHelper = fleetCleanupHelper;
        this.auditService = auditService;
    }

    @Transactional
    public BusResponse create(UUID userId, BusRequest request) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        Instant now = Instant.now();
        Bus bus = new Bus();
        bus.setOperatorId(operator.getId());
        apply(bus, request);
        bus.setCreatedAt(now);
        bus.setUpdatedAt(now);
        return toResponse(busRepository.saveAndFlush(bus));
    }

    public List<BusResponse> list(UUID userId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        return busRepository.findAllByOperatorId(operator.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    public BusResponse get(UUID userId, UUID busId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        return toResponse(findBus(operator.getId(), busId));
    }

    @Transactional
    public BusResponse update(UUID userId, UUID busId, BusRequest request) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        Bus bus = findBus(operator.getId(), busId);
        apply(bus, request);
        bus.setUpdatedAt(Instant.now());
        return toResponse(busRepository.saveAndFlush(bus));
    }

    @Transactional
    public void delete(UUID userId, UUID busId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        Bus bus = findBus(operator.getId(), busId);
        fleetCleanupHelper.deleteBus(bus.getId());
        auditService.record(
                userId,
                "BUS_DELETED",
                "BUS",
                bus.getId(),
                Map.of("registrationNumber", bus.getRegistrationNumber()),
                null);
    }

    private void apply(Bus bus, BusRequest request) {
        bus.setRegistrationNumber(request.registrationNumber().trim());
        bus.setModel(request.model());
        bus.setBusType(request.busType());
        bus.setCapacity(request.capacity());
        bus.setHasReservedSeats(request.hasReservedSeats());
        bus.setGpsDeviceId(request.gpsDeviceId());
        bus.setActive(request.active() == null || request.active());
    }

    private Bus findBus(UUID operatorId, UUID busId) {
        return busRepository.findByIdAndOperatorId(busId, operatorId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Bus not found"));
    }

    private BusResponse toResponse(Bus bus) {
        return new BusResponse(
                bus.getId(),
                bus.getRegistrationNumber(),
                bus.getModel(),
                bus.getBusType(),
                bus.getCapacity(),
                bus.isHasReservedSeats(),
                bus.getGpsDeviceId(),
                bus.isActive());
    }
}
