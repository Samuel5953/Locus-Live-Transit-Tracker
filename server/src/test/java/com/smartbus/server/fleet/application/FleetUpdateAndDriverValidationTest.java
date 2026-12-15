package com.smartbus.server.fleet.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.fleet.api.dto.BusRequest;
import com.smartbus.server.fleet.api.dto.DriverRequest;
import com.smartbus.server.fleet.api.dto.DriverResponse;
import com.smartbus.server.fleet.api.dto.DriverUpdateRequest;
import com.smartbus.server.fleet.api.dto.TripRequest;
import com.smartbus.server.fleet.api.dto.TripResponse;
import com.smartbus.server.fleet.api.dto.TripUpdateRequest;
import com.smartbus.server.fleet.domain.Bus;
import com.smartbus.server.fleet.domain.Schedule;
import com.smartbus.server.fleet.infrastructure.BusRepository;
import com.smartbus.server.fleet.infrastructure.ScheduleRepository;
import com.smartbus.server.identity.application.AuditService;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.domain.Driver;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.DriverRepository;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.SeatInventoryRepository;
import com.smartbus.server.trips.infrastructure.TripRepository;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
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
class FleetUpdateAndDriverValidationTest {

    @Mock private DriverRepository driverRepository;
    @Mock private AppUserRepository appUserRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private OperatorContextService operatorContextService;
    @Mock private FleetCleanupHelper fleetCleanupHelper;
    @Mock private AuditService auditService;

    @Mock private TripRepository tripRepository;
    @Mock private ScheduleRepository scheduleRepository;
    @Mock private BusRepository busRepository;
    @Mock private SeatInventoryRepository seatInventoryRepository;

    private UUID userId;
    private UUID operatorId;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        operatorId = UUID.randomUUID();
    }

    private void stubVerifiedOperator() {
        BusOperator operator = new BusOperator();
        operator.setId(operatorId);
        when(operatorContextService.requireVerifiedOperator(userId)).thenReturn(operator);
    }

    @Test
    void rejectsDriverUnder21YearsOldOnCreateAndUpdate() {
        stubVerifiedOperator();
        DriverService driverService = new DriverService(
                driverRepository, appUserRepository, passwordEncoder, operatorContextService, fleetCleanupHelper, auditService);
        LocalDate underageDob = LocalDate.now(ZoneOffset.UTC).minusYears(21).plusDays(1);

        assertThatThrownBy(() -> driverService.create(
                userId,
                new DriverRequest(
                        "young@example.com",
                        "DriverPass123!",
                        "Young Driver",
                        "+15550001111",
                        "LIC-YOUNG",
                        underageDob,
                        LocalDate.now(ZoneOffset.UTC))))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException business = (BusinessException) ex;
                    assertThat(business.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(business.getMessage()).contains("21");
                });

        UUID driverId = UUID.randomUUID();
        UUID driverUserId = UUID.randomUUID();
        Driver existingDriver = new Driver();
        existingDriver.setId(driverId);
        existingDriver.setUserId(driverUserId);
        AppUser existingUser = new AppUser();
        existingUser.setId(driverUserId);
        when(driverRepository.findByIdAndOperatorId(driverId, operatorId)).thenReturn(Optional.of(existingDriver));
        when(appUserRepository.findById(driverUserId)).thenReturn(Optional.of(existingUser));

        assertThatThrownBy(() -> driverService.update(
                userId,
                driverId,
                new DriverUpdateRequest(
                        "young@example.com",
                        null,
                        "Young Driver",
                        "+15550001111",
                        "LIC-YOUNG",
                        underageDob,
                        LocalDate.now(ZoneOffset.UTC),
                        "ACTIVE")))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    @Test
    void acceptsDriverExactly21YearsOldAndUpdatesDriverDetails() {
        stubVerifiedOperator();
        DriverService driverService = new DriverService(
                driverRepository, appUserRepository, passwordEncoder, operatorContextService, fleetCleanupHelper, auditService);
        LocalDate exact21Dob = LocalDate.now(ZoneOffset.UTC).minusYears(21);
        UUID driverId = UUID.randomUUID();
        UUID driverUserId = UUID.randomUUID();

        when(passwordEncoder.encode("DriverPass123!")).thenReturn("hashed");
        when(appUserRepository.saveAndFlush(any(AppUser.class))).thenAnswer(inv -> {
            AppUser u = inv.getArgument(0);
            if (u.getId() == null) {
                u.setId(driverUserId);
            }
            return u;
        });
        when(driverRepository.saveAndFlush(any(Driver.class))).thenAnswer(inv -> {
            Driver d = inv.getArgument(0);
            if (d.getId() == null) {
                d.setId(driverId);
            }
            return d;
        });

        DriverResponse created = driverService.create(
                userId,
                new DriverRequest(
                        "asha@example.com",
                        "DriverPass123!",
                        "Asha Verma",
                        "+919999999999",
                        "LIC-100",
                        exact21Dob,
                        LocalDate.of(2026, 1, 10)));

        assertThat(created.dateOfBirth()).isEqualTo(exact21Dob);
        assertThat(created.phone()).isEqualTo("+919999999999");

        Driver existingDriver = new Driver();
        existingDriver.setId(driverId);
        existingDriver.setUserId(driverUserId);
        existingDriver.setStatus("ACTIVE");
        AppUser existingUser = new AppUser();
        existingUser.setId(driverUserId);

        when(driverRepository.findByIdAndOperatorId(driverId, operatorId)).thenReturn(Optional.of(existingDriver));
        when(appUserRepository.findById(driverUserId)).thenReturn(Optional.of(existingUser));

        DriverResponse updated = driverService.update(
                userId,
                driverId,
                new DriverUpdateRequest(
                        "asha.updated@example.com",
                        null,
                        "Asha K. Verma",
                        "+918888888888",
                        "LIC-101",
                        exact21Dob.minusYears(2),
                        LocalDate.of(2026, 2, 1),
                        "SUSPENDED"));

        assertThat(updated.email()).isEqualTo("asha.updated@example.com");
        assertThat(updated.fullName()).isEqualTo("Asha K. Verma");
        assertThat(updated.phone()).isEqualTo("+918888888888");
        assertThat(updated.licenseNumber()).isEqualTo("LIC-101");
        assertThat(updated.status()).isEqualTo("SUSPENDED");
        verify(auditService).record(eq(userId), eq("DRIVER_UPDATED"), eq("DRIVER"), eq(driverId), any(), eq(null));
    }

    @Test
    void updatesTripScheduleDriverDateAndStatus() {
        stubVerifiedOperator();
        TripService tripService = new TripService(
                tripRepository, scheduleRepository, busRepository, driverRepository, seatInventoryRepository,
                operatorContextService, fleetCleanupHelper, auditService);
        UUID tripId = UUID.randomUUID();
        UUID scheduleId = UUID.randomUUID();
        UUID routeId = UUID.randomUUID();
        UUID busId = UUID.randomUUID();
        UUID driverId = UUID.randomUUID();

        Trip trip = new Trip();
        trip.setId(tripId);
        trip.setScheduleId(scheduleId);
        trip.setStatus("SCHEDULED");
        trip.setGpsStatus("NO_SIGNAL");

        Schedule schedule = new Schedule();
        schedule.setId(scheduleId);
        schedule.setRouteId(routeId);
        schedule.setBusId(busId);
        schedule.setDepartureTime(LocalTime.of(9, 15));
        schedule.setDurationMinutes(120);
        schedule.setActive(true);

        Bus bus = new Bus();
        bus.setId(busId);
        bus.setActive(true);

        Driver driver = new Driver();
        driver.setId(driverId);
        driver.setStatus("ACTIVE");

        when(tripRepository.findByIdAndOperatorId(tripId, operatorId)).thenReturn(Optional.of(trip));
        when(scheduleRepository.findByIdAndOperatorId(scheduleId, operatorId)).thenReturn(Optional.of(schedule));
        when(busRepository.findByIdAndOperatorId(busId, operatorId)).thenReturn(Optional.of(bus));
        when(driverRepository.findByIdAndOperatorId(driverId, operatorId)).thenReturn(Optional.of(driver));
        LocalDate futureDate = LocalDate.now(ZoneOffset.UTC).plusDays(7);
        when(tripRepository.findByScheduleIdAndServiceDate(scheduleId, futureDate))
                .thenReturn(Optional.empty());
        when(tripRepository.saveAndFlush(any(Trip.class))).thenAnswer(inv -> inv.getArgument(0));
        when(seatInventoryRepository.countByTripId(tripId)).thenReturn(40L);

        TripResponse updated = tripService.update(
                userId,
                tripId,
                new TripUpdateRequest(scheduleId, futureDate, driverId, "IN_PROGRESS"));

        assertThat(updated.serviceDate()).isEqualTo(futureDate);
        assertThat(updated.driverId()).isEqualTo(driverId);
        assertThat(updated.status()).isEqualTo("IN_PROGRESS");
        verify(auditService).record(eq(userId), eq("TRIP_UPDATED"), eq("TRIP"), eq(tripId), any(), eq(null));
    }

    @Test
    void rejectsCreatingTripInThePast() {
        stubVerifiedOperator();
        TripService tripService = new TripService(
                tripRepository, scheduleRepository, busRepository, driverRepository, seatInventoryRepository,
                operatorContextService, fleetCleanupHelper, auditService);
        LocalDate yesterday = LocalDate.now(ZoneOffset.UTC).minusDays(1);

        assertThatThrownBy(() -> tripService.create(
                userId,
                new TripRequest(UUID.randomUUID(), yesterday, null)))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    @Test
    void enforcesMax75SeatsOnBusRequest() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        BusRequest valid = new BusRequest("DL-01-AB-7500", "Volvo", "AC_SEATER", 75, true, null, true);
        BusRequest tooLarge = new BusRequest("DL-01-AB-7600", "Volvo", "AC_SEATER", 76, true, null, true);

        assertThat(validator.validate(valid)).isEmpty();
        assertThat(validator.validate(tooLarge)).isNotEmpty();
    }
}
