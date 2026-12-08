package com.smartbus.server.analytics;

import com.smartbus.server.analytics.api.dto.OccupancyResponse;
import com.smartbus.server.analytics.application.OccupancyService;
import com.smartbus.server.tracking.application.DriverContextService;
import com.smartbus.server.trips.domain.OccupancyRecord;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.OccupancyRecordRepository;
import com.smartbus.server.trips.infrastructure.SeatInventoryRepository;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OccupancyServiceTest {

    @Mock private TripRepository tripRepository;
    @Mock private OccupancyRecordRepository occupancyRecordRepository;
    @Mock private SeatInventoryRepository seatInventoryRepository;
    @Mock private DriverContextService driverContextService;

    @Test
    void usesFreshObservedCount() {
        UUID tripId = UUID.randomUUID();
        Trip trip = trip(tripId, Instant.now());
        OccupancyRecord record = record(tripId, 30, Instant.now());
        when(tripRepository.findById(tripId)).thenReturn(Optional.of(trip));
        when(seatInventoryRepository.countByTripId(tripId)).thenReturn(40L);
        when(seatInventoryRepository.countByTripIdAndStatus(tripId, "BOOKED")).thenReturn(12L);
        when(occupancyRecordRepository.findTop1ByTripIdOrderByRecordedAtDesc(tripId))
                .thenReturn(Optional.of(record));

        OccupancyResponse response = service().predict(tripId);

        assertThat(response.predictedPassengers()).isEqualTo(30);
        assertThat(response.basis()).isEqualTo("OBSERVED");
        assertThat(response.level()).isEqualTo("MEDIUM");
    }

    @Test
    void blendsHistoricalOccupancyWhenNoFreshReportExists() {
        UUID tripId = UUID.randomUUID();
        UUID historyTripId = UUID.randomUUID();
        Instant departure = Instant.parse("2026-01-01T09:00:00Z");
        Trip trip = trip(tripId, departure);
        Trip historical = trip(historyTripId, departure.minusSeconds(86400));
        when(tripRepository.findById(tripId)).thenReturn(Optional.of(trip));
        when(seatInventoryRepository.countByTripId(tripId)).thenReturn(40L);
        when(seatInventoryRepository.countByTripIdAndStatus(tripId, "BOOKED")).thenReturn(10L);
        when(occupancyRecordRepository.findTop1ByTripIdOrderByRecordedAtDesc(tripId))
                .thenReturn(Optional.empty());
        when(tripRepository.findAllByRouteIdAndPlannedDepartureBetween(eq(trip.getRouteId()), any(), any()))
                .thenReturn(List.of(historical));
        when(occupancyRecordRepository.findAllByTripIdInAndRecordedAtAfter(anyCollection(), any()))
                .thenReturn(List.of(record(historyTripId, 30, departure.minusSeconds(86400))));

        OccupancyResponse response = service().predict(tripId);

        assertThat(response.predictedPassengers()).isEqualTo(20);
        assertThat(response.basis()).isEqualTo("HISTORICAL");
        assertThat(response.sampleSize()).isEqualTo(1);
    }

    @Test
    void capsPredictionAtCapacity() {
        UUID tripId = UUID.randomUUID();
        Trip trip = trip(tripId, Instant.now());
        when(tripRepository.findById(tripId)).thenReturn(Optional.of(trip));
        when(seatInventoryRepository.countByTripId(tripId)).thenReturn(10L);
        when(seatInventoryRepository.countByTripIdAndStatus(tripId, "BOOKED")).thenReturn(12L);
        when(occupancyRecordRepository.findTop1ByTripIdOrderByRecordedAtDesc(tripId))
                .thenReturn(Optional.empty());

        OccupancyResponse response = service().predict(tripId);

        assertThat(response.predictedPassengers()).isEqualTo(10);
        assertThat(response.basis()).isEqualTo("BOOKINGS");
        assertThat(response.occupancyPercent()).isEqualTo(100.0);
    }

    private OccupancyService service() {
        return new OccupancyService(
                tripRepository, occupancyRecordRepository, seatInventoryRepository, driverContextService,
                15, 30, 90);
    }

    private Trip trip(UUID tripId, Instant departure) {
        Trip trip = new Trip();
        trip.setId(tripId);
        trip.setRouteId(UUID.randomUUID());
        trip.setPlannedDeparture(departure);
        trip.setPlannedArrival(departure.plusSeconds(3600));
        trip.setStatus("SCHEDULED");
        return trip;
    }

    private OccupancyRecord record(UUID tripId, int count, Instant at) {
        OccupancyRecord record = new OccupancyRecord();
        record.setTripId(tripId);
        record.setPassengerCount(count);
        record.setRecordedAt(at);
        return record;
    }
}
