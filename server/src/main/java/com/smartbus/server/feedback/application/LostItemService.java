package com.smartbus.server.feedback.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.feedback.api.dto.LostItemRequest;
import com.smartbus.server.feedback.api.dto.LostItemResponse;
import com.smartbus.server.feedback.domain.LostItem;
import com.smartbus.server.feedback.infrastructure.LostItemRepository;
import com.smartbus.server.fleet.infrastructure.BusStopRepository;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LostItemService {

    private static final Set<String> OPERATOR_STATUSES = Set.of("FOUND", "CLAIMED", "CLOSED");

    private final LostItemRepository lostItemRepository;
    private final TripRepository tripRepository;
    private final BusStopRepository busStopRepository;
    private final OperatorContextService operatorContextService;

    public LostItemService(
            LostItemRepository lostItemRepository,
            TripRepository tripRepository,
            BusStopRepository busStopRepository,
            OperatorContextService operatorContextService) {
        this.lostItemRepository = lostItemRepository;
        this.tripRepository = tripRepository;
        this.busStopRepository = busStopRepository;
        this.operatorContextService = operatorContextService;
    }

    @Transactional
    public LostItemResponse report(UUID userId, LostItemRequest request) {
        if (request.tripId() != null) {
            tripRepository.findById(request.tripId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Trip not found"));
        }
        if (request.stopId() != null && busStopRepository.findById(request.stopId()).isEmpty()) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Stop not found");
        }
        LostItem item = new LostItem();
        item.setReporterId(userId);
        item.setTripId(request.tripId());
        item.setStopId(request.stopId());
        item.setItemName(request.itemName().trim());
        item.setDescription(trim(request.description()));
        item.setContactPhone(trim(request.contactPhone()));
        item.setStatus("REPORTED");
        item.setReportedAt(Instant.now());
        return toResponse(lostItemRepository.save(item));
    }

    @Transactional(readOnly = true)
    public List<LostItemResponse> listMine(UUID userId) {
        return lostItemRepository.findAllByReporterIdOrderByReportedAtDesc(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public LostItemResponse closeMine(UUID userId, UUID itemId) {
        LostItem item = lostItemRepository.findByIdAndReporterId(itemId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Lost item report not found"));
        if ("CLOSED".equals(item.getStatus()) || "CLAIMED".equals(item.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "Lost item report is already resolved");
        }
        item.setStatus("CLOSED");
        item.setResolvedAt(Instant.now());
        return toResponse(lostItemRepository.save(item));
    }

    @Transactional(readOnly = true)
    public List<LostItemResponse> listForOperator(UUID userId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        List<UUID> tripIds = tripRepository.findAllByOperatorIdOrderByPlannedDepartureDesc(operator.getId()).stream()
                .map(Trip::getId)
                .toList();
        if (tripIds.isEmpty()) {
            return List.of();
        }
        return lostItemRepository.findAllByTripIdInOrderByReportedAtDesc(tripIds).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public LostItemResponse updateStatus(UUID userId, UUID itemId, String status) {
        String normalized = status == null ? "" : status.trim().toUpperCase();
        if (!OPERATOR_STATUSES.contains(normalized)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "Status must be FOUND, CLAIMED or CLOSED");
        }
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        LostItem item = lostItemRepository.findById(itemId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Lost item report not found"));
        if (item.getTripId() == null) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Only trip-linked lost items are visible to operators");
        }
        Trip trip = tripRepository.findById(item.getTripId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Trip not found"));
        if (!trip.getOperatorId().equals(operator.getId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Lost item does not belong to this operator");
        }
        if ("CLOSED".equals(item.getStatus()) || "CLAIMED".equals(item.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "Lost item report is already resolved");
        }
        item.setStatus(normalized);
        if ("CLAIMED".equals(normalized) || "CLOSED".equals(normalized)) {
            item.setResolvedAt(Instant.now());
        }
        return toResponse(lostItemRepository.save(item));
    }

    private LostItemResponse toResponse(LostItem item) {
        return new LostItemResponse(
                item.getId(),
                item.getReporterId(),
                item.getTripId(),
                item.getStopId(),
                item.getItemName(),
                item.getDescription(),
                item.getContactPhone(),
                item.getStatus(),
                item.getReportedAt(),
                item.getResolvedAt());
    }

    private String trim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
