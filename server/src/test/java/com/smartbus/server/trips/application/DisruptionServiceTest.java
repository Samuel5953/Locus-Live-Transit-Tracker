package com.smartbus.server.trips.application;

import com.smartbus.server.booking.domain.Booking;
import com.smartbus.server.booking.infrastructure.BookingRepository;
import com.smartbus.server.fleet.infrastructure.RouteRepository;
import com.smartbus.server.identity.application.AuditService;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.domain.Driver;
import com.smartbus.server.identity.infrastructure.DriverRepository;
import com.smartbus.server.notifications.application.NotificationService;
import com.smartbus.server.trips.api.dto.DisruptionRequest;
import com.smartbus.server.trips.api.dto.DisruptionResponse;
import com.smartbus.server.trips.domain.ServiceDisruption;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.ServiceDisruptionRepository;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DisruptionServiceTest {

    @Mock private ServiceDisruptionRepository disruptionRepository;
    @Mock private TripRepository tripRepository;
    @Mock private RouteRepository routeRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private DriverRepository driverRepository;
    @Mock private OperatorContextService operatorContextService;
    @Mock private NotificationService notificationService;
    @Mock private AuditService auditService;

    @InjectMocks private DisruptionService disruptionService;

    @Test
    void createsDisruptionAndFansOutToPassengerAndDriver() {
        UUID operatorUserId = UUID.randomUUID();
        UUID operatorId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        UUID routeId = UUID.randomUUID();
        UUID driverId = UUID.randomUUID();
        UUID driverUserId = UUID.randomUUID();
        UUID passengerUserId = UUID.randomUUID();
        UUID disruptionId = UUID.randomUUID();

        BusOperator operator = new BusOperator();
        operator.setId(operatorId);
        Trip trip = new Trip();
        trip.setId(tripId);
        trip.setRouteId(routeId);
        trip.setDriverId(driverId);
        Booking booking = new Booking();
        booking.setUserId(passengerUserId);
        booking.setTripId(tripId);
        Driver driver = new Driver();
        driver.setId(driverId);
        driver.setUserId(driverUserId);

        when(operatorContextService.requireVerifiedOperator(operatorUserId)).thenReturn(operator);
        when(tripRepository.findByIdAndOperatorId(tripId, operatorId)).thenReturn(Optional.of(trip));
        when(bookingRepository.findAllByTripIdAndStatus(tripId, "CONFIRMED")).thenReturn(List.of(booking));
        when(driverRepository.findById(driverId)).thenReturn(Optional.of(driver));
        when(disruptionRepository.saveAndFlush(any(ServiceDisruption.class))).thenAnswer(invocation -> {
            ServiceDisruption saved = invocation.getArgument(0);
            saved.setId(disruptionId);
            return saved;
        });

        DisruptionResponse response = disruptionService.create(
                operatorUserId,
                new DisruptionRequest(tripId, null, "DELAY", "HIGH", "Signal failure", null, null));

        assertThat(response.id()).isEqualTo(disruptionId);
        assertThat(response.tripId()).isEqualTo(tripId);
        assertThat(response.routeId()).isEqualTo(routeId);
        assertThat(response.active()).isTrue();
        verify(notificationService).create(
                eq(passengerUserId), eq(tripId), eq("SERVICE_DISRUPTION"), any(), any(), any(Map.class));
        verify(notificationService).create(
                eq(driverUserId), eq(tripId), eq("SERVICE_DISRUPTION"), any(), any(), any(Map.class));
        verify(auditService).record(eq(operatorUserId), eq("DISRUPTION_CREATED"),
                eq("SERVICE_DISRUPTION"), eq(disruptionId), any(Map.class), eq(null));
    }
}
