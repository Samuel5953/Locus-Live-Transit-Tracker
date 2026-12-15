package com.smartbus.server.fleet.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.fleet.domain.Bus;
import com.smartbus.server.fleet.domain.BusStop;
import com.smartbus.server.fleet.domain.Route;
import com.smartbus.server.fleet.domain.Schedule;
import com.smartbus.server.fleet.infrastructure.BusRepository;
import com.smartbus.server.fleet.infrastructure.BusStopRepository;
import com.smartbus.server.fleet.infrastructure.RouteRepository;
import com.smartbus.server.fleet.infrastructure.RouteStopRepository;
import com.smartbus.server.fleet.infrastructure.ScheduleRepository;
import com.smartbus.server.identity.application.AuditService;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.domain.Driver;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.DriverRepository;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.SeatInventoryRepository;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FleetDeletionServicesTest {

    @Mock private BusRepository busRepository;
    @Mock private BusStopRepository busStopRepository;
    @Mock private RouteRepository routeRepository;
    @Mock private RouteStopRepository routeStopRepository;
    @Mock private DriverRepository driverRepository;
    @Mock private AppUserRepository appUserRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private ScheduleRepository scheduleRepository;
    @Mock private TripRepository tripRepository;
    @Mock private SeatInventoryRepository seatInventoryRepository;
    @Mock private OperatorContextService operatorContextService;
    @Mock private FleetCleanupHelper fleetCleanupHelper;
    @Mock private AuditService auditService;

    private UUID userId;
    private UUID operatorId;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        operatorId = UUID.randomUUID();
        BusOperator operator = new BusOperator();
        operator.setId(operatorId);
        when(operatorContextService.requireVerifiedOperator(userId)).thenReturn(operator);
    }

    @Test
    void deletesOwnedBusAndRejectsForeignBus() {
        BusService service = new BusService(busRepository, operatorContextService, fleetCleanupHelper, auditService);
        UUID busId = UUID.randomUUID();
        UUID missingId = UUID.randomUUID();
        Bus bus = new Bus();
        bus.setId(busId);
        bus.setRegistrationNumber("DL-01-AB-1234");
        when(busRepository.findByIdAndOperatorId(busId, operatorId)).thenReturn(Optional.of(bus));
        when(busRepository.findByIdAndOperatorId(missingId, operatorId)).thenReturn(Optional.empty());

        service.delete(userId, busId);

        verify(fleetCleanupHelper).deleteBus(busId);
        verify(auditService).record(eq(userId), eq("BUS_DELETED"), eq("BUS"), eq(busId), any(), eq(null));
        assertNotFound(() -> service.delete(userId, missingId));
    }

    @Test
    void deletesOwnedStopRouteDriverScheduleAndTrip() {
        BusStopService stopService = new BusStopService(
                busStopRepository, operatorContextService, fleetCleanupHelper, auditService);
        RouteService routeService = new RouteService(
                routeRepository, routeStopRepository, busStopRepository, operatorContextService, fleetCleanupHelper, auditService);
        DriverService driverService = new DriverService(
                driverRepository, appUserRepository, passwordEncoder, operatorContextService, fleetCleanupHelper, auditService);
        ScheduleService scheduleService = new ScheduleService(
                scheduleRepository, routeRepository, busRepository, operatorContextService, fleetCleanupHelper, auditService);
        TripService tripService = new TripService(
                tripRepository, scheduleRepository, busRepository, driverRepository, seatInventoryRepository,
                operatorContextService, fleetCleanupHelper, auditService);

        UUID stopId = UUID.randomUUID();
        BusStop stop = new BusStop();
        stop.setId(stopId);
        stop.setCode("STP-1");
        when(busStopRepository.findByIdAndOperatorId(stopId, operatorId)).thenReturn(Optional.of(stop));
        stopService.delete(userId, stopId);
        verify(fleetCleanupHelper).deleteStop(operatorId, stopId);
        verify(auditService).record(eq(userId), eq("STOP_DELETED"), eq("BUS_STOP"), eq(stopId), any(), eq(null));

        UUID routeId = UUID.randomUUID();
        Route route = new Route();
        route.setId(routeId);
        route.setCode("RT-1");
        when(routeRepository.findByIdAndOperatorId(routeId, operatorId)).thenReturn(Optional.of(route));
        routeService.delete(userId, routeId);
        verify(fleetCleanupHelper).deleteRoute(routeId);
        verify(auditService).record(eq(userId), eq("ROUTE_DELETED"), eq("ROUTE"), eq(routeId), any(), eq(null));

        UUID driverId = UUID.randomUUID();
        UUID driverUserId = UUID.randomUUID();
        Driver driver = new Driver();
        driver.setId(driverId);
        driver.setUserId(driverUserId);
        driver.setLicenseNumber("LIC-1");
        when(driverRepository.findByIdAndOperatorId(driverId, operatorId)).thenReturn(Optional.of(driver));
        driverService.delete(userId, driverId);
        verify(fleetCleanupHelper).deleteDriver(driverId, driverUserId);
        verify(auditService).record(eq(userId), eq("DRIVER_DELETED"), eq("DRIVER"), eq(driverId), any(), eq(null));

        UUID scheduleId = UUID.randomUUID();
        Schedule schedule = new Schedule();
        schedule.setId(scheduleId);
        schedule.setRouteId(routeId);
        when(scheduleRepository.findByIdAndOperatorId(scheduleId, operatorId)).thenReturn(Optional.of(schedule));
        scheduleService.delete(userId, scheduleId);
        verify(fleetCleanupHelper).deleteSchedule(scheduleId);
        verify(auditService).record(eq(userId), eq("SCHEDULE_DELETED"), eq("SCHEDULE"), eq(scheduleId), any(), eq(null));

        UUID tripId = UUID.randomUUID();
        Trip trip = new Trip();
        trip.setId(tripId);
        trip.setServiceDate(LocalDate.of(2026, 12, 16));
        when(tripRepository.findByIdAndOperatorId(tripId, operatorId)).thenReturn(Optional.of(trip));
        tripService.delete(userId, tripId);
        verify(fleetCleanupHelper).deleteTrip(tripId);
        verify(auditService).record(eq(userId), eq("TRIP_DELETED"), eq("TRIP"), eq(tripId), any(), eq(null));
    }

    private void assertNotFound(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
}
