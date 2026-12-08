package com.smartbus.server.feedback.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.booking.infrastructure.BookingRepository;
import com.smartbus.server.feedback.api.dto.FeedbackRequest;
import com.smartbus.server.feedback.api.dto.FeedbackResponse;
import com.smartbus.server.feedback.api.dto.FeedbackSummaryResponse;
import com.smartbus.server.feedback.domain.PassengerFeedback;
import com.smartbus.server.feedback.infrastructure.PassengerFeedbackRepository;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FeedbackService {

    private final PassengerFeedbackRepository feedbackRepository;
    private final TripRepository tripRepository;
    private final BookingRepository bookingRepository;
    private final OperatorContextService operatorContextService;

    public FeedbackService(
            PassengerFeedbackRepository feedbackRepository,
            TripRepository tripRepository,
            BookingRepository bookingRepository,
            OperatorContextService operatorContextService) {
        this.feedbackRepository = feedbackRepository;
        this.tripRepository = tripRepository;
        this.bookingRepository = bookingRepository;
        this.operatorContextService = operatorContextService;
    }

    @Transactional
    public FeedbackResponse create(UUID userId, FeedbackRequest request) {
        if (request.rating() < 1 || request.rating() > 5) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Rating must be between 1 and 5");
        }
        Trip trip = null;
        if (request.tripId() != null) {
            trip = tripRepository.findById(request.tripId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Trip not found"));
            if (!bookingRepository.existsByUserIdAndTripIdAndStatus(userId, trip.getId(), "CONFIRMED")) {
                throw new BusinessException(ErrorCode.FORBIDDEN,
                        "Only passengers with a confirmed booking can rate this trip");
            }
            if (feedbackRepository.existsByUserIdAndTripId(userId, trip.getId())) {
                throw new BusinessException(ErrorCode.CONFLICT, "Feedback already submitted for this trip");
            }
        }

        PassengerFeedback feedback = new PassengerFeedback();
        feedback.setUserId(userId);
        feedback.setTripId(trip == null ? null : trip.getId());
        feedback.setBusId(request.busId() != null ? request.busId() : trip == null ? null : trip.getBusId());
        feedback.setRating(request.rating());
        feedback.setComment(trim(request.comment()));
        feedback.setStatus("PUBLISHED");
        feedback.setCreatedAt(Instant.now());
        return toResponse(feedbackRepository.save(feedback));
    }

    @Transactional(readOnly = true)
    public List<FeedbackResponse> listMine(UUID userId) {
        return feedbackRepository.findAllByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FeedbackResponse> listForOperator(UUID userId) {
        return operatorFeedback(userId).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public FeedbackSummaryResponse summaryForOperator(UUID userId) {
        List<PassengerFeedback> feedback = operatorFeedback(userId);
        Map<Integer, Long> distribution = new LinkedHashMap<>();
        for (int rating = 1; rating <= 5; rating++) {
            distribution.put(rating, 0L);
        }
        for (PassengerFeedback item : feedback) {
            distribution.merge(item.getRating(), 1L, Long::sum);
        }
        double average = feedback.stream().mapToInt(PassengerFeedback::getRating).average().orElse(0);
        double rounded = Math.round(average * 10.0) / 10.0;
        return new FeedbackSummaryResponse(rounded, feedback.size(), distribution);
    }

    private List<PassengerFeedback> operatorFeedback(UUID userId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        List<UUID> tripIds = tripRepository.findAllByOperatorIdOrderByPlannedDepartureDesc(operator.getId()).stream()
                .map(Trip::getId)
                .toList();
        if (tripIds.isEmpty()) {
            return List.of();
        }
        return feedbackRepository.findAllByTripIdInOrderByCreatedAtDesc(tripIds);
    }

    private FeedbackResponse toResponse(PassengerFeedback feedback) {
        return new FeedbackResponse(
                feedback.getId(),
                feedback.getUserId(),
                feedback.getTripId(),
                feedback.getBusId(),
                feedback.getRating(),
                feedback.getComment(),
                feedback.getStatus(),
                feedback.getCreatedAt());
    }

    private String trim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
