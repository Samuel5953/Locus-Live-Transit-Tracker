package com.smartbus.server.feedback;

import com.smartbus.common.error.BusinessException;
import com.smartbus.server.booking.infrastructure.BookingRepository;
import com.smartbus.server.feedback.api.dto.FeedbackRequest;
import com.smartbus.server.feedback.api.dto.FeedbackResponse;
import com.smartbus.server.feedback.api.dto.FeedbackSummaryResponse;
import com.smartbus.server.feedback.application.FeedbackService;
import com.smartbus.server.feedback.domain.PassengerFeedback;
import com.smartbus.server.feedback.infrastructure.PassengerFeedbackRepository;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FeedbackServiceTest {

    @Mock private PassengerFeedbackRepository feedbackRepository;
    @Mock private TripRepository tripRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private OperatorContextService operatorContextService;

    @InjectMocks private FeedbackService feedbackService;

    @Test
    void requiresConfirmedBookingBeforeRatingTrip() {
        UUID userId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        Trip trip = new Trip();
        trip.setId(tripId);
        when(tripRepository.findById(tripId)).thenReturn(Optional.of(trip));
        when(bookingRepository.existsByUserIdAndTripIdAndStatus(userId, tripId, "CONFIRMED"))
                .thenReturn(false);

        assertThatThrownBy(() -> feedbackService.create(userId, new FeedbackRequest(tripId, null, 4, "Nice")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("confirmed booking");

        verify(feedbackRepository, never()).save(any(PassengerFeedback.class));
    }

    @Test
    void rejectsSecondFeedbackForSameTrip() {
        UUID userId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        Trip trip = new Trip();
        trip.setId(tripId);
        when(tripRepository.findById(tripId)).thenReturn(Optional.of(trip));
        when(bookingRepository.existsByUserIdAndTripIdAndStatus(userId, tripId, "CONFIRMED"))
                .thenReturn(true);
        when(feedbackRepository.existsByUserIdAndTripId(userId, tripId)).thenReturn(true);

        assertThatThrownBy(() -> feedbackService.create(userId, new FeedbackRequest(tripId, null, 5, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("already submitted");
    }

    @Test
    void storesFeedbackWithTripBusWhenBusIsOmitted() {
        UUID userId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        UUID busId = UUID.randomUUID();
        Trip trip = new Trip();
        trip.setId(tripId);
        trip.setBusId(busId);
        when(tripRepository.findById(tripId)).thenReturn(Optional.of(trip));
        when(bookingRepository.existsByUserIdAndTripIdAndStatus(userId, tripId, "CONFIRMED"))
                .thenReturn(true);
        when(feedbackRepository.save(any(PassengerFeedback.class))).thenAnswer(invocation -> {
            PassengerFeedback saved = invocation.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        FeedbackResponse response = feedbackService.create(
                userId, new FeedbackRequest(tripId, null, 5, "  Great trip  "));

        assertThat(response.tripId()).isEqualTo(tripId);
        assertThat(response.busId()).isEqualTo(busId);
        assertThat(response.rating()).isEqualTo(5);
        assertThat(response.comment()).isEqualTo("Great trip");
        assertThat(response.status()).isEqualTo("PUBLISHED");
    }

    @Test
    void summaryBuildsRatingDistributionForOperator() {
        UUID userId = UUID.randomUUID();
        UUID operatorId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        BusOperator operator = new BusOperator();
        operator.setId(operatorId);
        Trip trip = new Trip();
        trip.setId(tripId);
        when(operatorContextService.requireVerifiedOperator(userId)).thenReturn(operator);
        when(tripRepository.findAllByOperatorIdOrderByPlannedDepartureDesc(operatorId))
                .thenReturn(List.of(trip));
        when(feedbackRepository.findAllByTripIdInOrderByCreatedAtDesc(List.of(tripId)))
                .thenReturn(List.of(feedback(5), feedback(4), feedback(4), feedback(1)));

        FeedbackSummaryResponse summary = feedbackService.summaryForOperator(userId);

        assertThat(summary.count()).isEqualTo(4);
        assertThat(summary.averageRating()).isEqualTo(3.5);
        assertThat(summary.distribution()).containsEntry(1, 1L);
        assertThat(summary.distribution()).containsEntry(4, 2L);
        assertThat(summary.distribution()).containsEntry(5, 1L);
    }

    private PassengerFeedback feedback(int rating) {
        PassengerFeedback feedback = new PassengerFeedback();
        feedback.setRating(rating);
        return feedback;
    }
}
