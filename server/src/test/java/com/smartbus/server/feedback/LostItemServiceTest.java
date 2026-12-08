package com.smartbus.server.feedback;

import com.smartbus.common.error.BusinessException;
import com.smartbus.server.feedback.api.dto.LostItemRequest;
import com.smartbus.server.feedback.api.dto.LostItemResponse;
import com.smartbus.server.feedback.application.LostItemService;
import com.smartbus.server.feedback.domain.LostItem;
import com.smartbus.server.feedback.infrastructure.LostItemRepository;
import com.smartbus.server.fleet.infrastructure.BusStopRepository;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.TripRepository;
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
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LostItemServiceTest {

    @Mock private LostItemRepository lostItemRepository;
    @Mock private TripRepository tripRepository;
    @Mock private BusStopRepository busStopRepository;
    @Mock private OperatorContextService operatorContextService;

    @InjectMocks private LostItemService lostItemService;

    @Test
    void reportsLostItemAsReportedStatus() {
        UUID userId = UUID.randomUUID();
        when(lostItemRepository.save(any(LostItem.class))).thenAnswer(invocation -> {
            LostItem saved = invocation.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        LostItemResponse response = lostItemService.report(
                userId, new LostItemRequest(null, null, "  Black umbrella  ", "  On the bus  ", null));

        assertThat(response.itemName()).isEqualTo("Black umbrella");
        assertThat(response.description()).isEqualTo("On the bus");
        assertThat(response.status()).isEqualTo("REPORTED");
        assertThat(response.reporterId()).isEqualTo(userId);
    }

    @Test
    void closesPassengerOwnReport() {
        UUID userId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        LostItem item = new LostItem();
        item.setId(itemId);
        item.setReporterId(userId);
        item.setStatus("REPORTED");
        when(lostItemRepository.findByIdAndReporterId(itemId, userId)).thenReturn(Optional.of(item));
        when(lostItemRepository.save(any(LostItem.class))).thenAnswer(invocation -> invocation.getArgument(0));

        LostItemResponse response = lostItemService.closeMine(userId, itemId);

        assertThat(response.status()).isEqualTo("CLOSED");
        assertThat(response.resolvedAt()).isNotNull();
    }

    @Test
    void operatorCannotUpdateLostItemFromAnotherOperator() {
        UUID userId = UUID.randomUUID();
        UUID operatorId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        BusOperator operator = new BusOperator();
        operator.setId(operatorId);
        Trip trip = new Trip();
        trip.setId(tripId);
        trip.setOperatorId(UUID.randomUUID());
        LostItem item = new LostItem();
        item.setId(itemId);
        item.setTripId(tripId);
        item.setStatus("REPORTED");
        when(operatorContextService.requireVerifiedOperator(userId)).thenReturn(operator);
        when(lostItemRepository.findById(itemId)).thenReturn(Optional.of(item));
        when(tripRepository.findById(tripId)).thenReturn(Optional.of(trip));

        assertThatThrownBy(() -> lostItemService.updateStatus(userId, itemId, "FOUND"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("does not belong");
    }

    @Test
    void operatorMarksItemFound() {
        UUID userId = UUID.randomUUID();
        UUID operatorId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        BusOperator operator = new BusOperator();
        operator.setId(operatorId);
        Trip trip = new Trip();
        trip.setId(tripId);
        trip.setOperatorId(operatorId);
        LostItem item = new LostItem();
        item.setId(itemId);
        item.setTripId(tripId);
        item.setStatus("REPORTED");
        when(operatorContextService.requireVerifiedOperator(userId)).thenReturn(operator);
        when(lostItemRepository.findById(itemId)).thenReturn(Optional.of(item));
        when(tripRepository.findById(tripId)).thenReturn(Optional.of(trip));
        when(lostItemRepository.save(any(LostItem.class))).thenAnswer(invocation -> invocation.getArgument(0));

        LostItemResponse response = lostItemService.updateStatus(userId, itemId, "found");

        assertThat(response.status()).isEqualTo("FOUND");
    }
}
