package com.smartbus.server.tracking.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.fleet.domain.Route;
import com.smartbus.server.fleet.infrastructure.RouteRepository;
import com.smartbus.server.identity.application.AuditService;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.domain.Driver;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import com.smartbus.server.identity.infrastructure.DriverRepository;
import com.smartbus.server.notifications.application.NotificationService;
import com.smartbus.server.tracking.api.dto.DriverGrievanceRequest;
import com.smartbus.server.tracking.api.dto.DriverGrievanceResponse;
import com.smartbus.server.tracking.api.dto.DriverGrievanceStatusRequest;
import com.smartbus.server.tracking.api.dto.DriverLeaveDecisionRequest;
import com.smartbus.server.tracking.api.dto.DriverLeaveRequestDto;
import com.smartbus.server.tracking.api.dto.DriverLeaveResponse;
import com.smartbus.server.tracking.domain.DriverGrievance;
import com.smartbus.server.tracking.domain.DriverLeaveRequest;
import com.smartbus.server.tracking.infrastructure.DriverGrievanceRepository;
import com.smartbus.server.tracking.infrastructure.DriverLeaveRequestRepository;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DriverPortalRequestServiceTest {

    @Mock private DriverContextService driverContextService;
    @Mock private OperatorContextService operatorContextService;
    @Mock private DriverLeaveRequestRepository leaveRepository;
    @Mock private DriverGrievanceRepository grievanceRepository;
    @Mock private DriverRepository driverRepository;
    @Mock private AppUserRepository appUserRepository;
    @Mock private BusOperatorRepository busOperatorRepository;
    @Mock private TripRepository tripRepository;
    @Mock private RouteRepository routeRepository;
    @Mock private NotificationService notificationService;
    @Mock private AuditService auditService;

    private DriverPortalRequestService service;

    private UUID driverUserId;
    private UUID driverId;
    private UUID operatorUserId;
    private UUID operatorId;
    private Driver driver;
    private AppUser driverUser;
    private BusOperator operator;

    @BeforeEach
    void setUp() {
        service = new DriverPortalRequestService(
                driverContextService,
                operatorContextService,
                leaveRepository,
                grievanceRepository,
                driverRepository,
                appUserRepository,
                busOperatorRepository,
                tripRepository,
                routeRepository,
                notificationService,
                auditService);

        driverUserId = UUID.randomUUID();
        driverId = UUID.randomUUID();
        operatorUserId = UUID.randomUUID();
        operatorId = UUID.randomUUID();

        driver = new Driver();
        driver.setId(driverId);
        driver.setUserId(driverUserId);
        driver.setOperatorId(operatorId);
        driver.setLicenseNumber("MH-12-9001");

        driverUser = new AppUser();
        driverUser.setId(driverUserId);
        driverUser.setFullName("Rohan Sharma");
        driverUser.setEmail("rohan.driver@smartbus.test");

        operator = new BusOperator();
        operator.setId(operatorId);
        operator.setUserId(operatorUserId);
    }

    @Test
    void driverCanSubmitLeaveAndOperatorCanApproveWithNotification() {
        LocalDate start = LocalDate.now(ZoneOffset.UTC).plusDays(2);
        LocalDate end = start.plusDays(1);
        UUID leaveId = UUID.randomUUID();

        when(driverContextService.requireDriver(driverUserId)).thenReturn(driver);
        when(appUserRepository.findById(driverUserId)).thenReturn(Optional.of(driverUser));
        when(busOperatorRepository.findById(operatorId)).thenReturn(Optional.of(operator));
        when(leaveRepository.saveAndFlush(any(DriverLeaveRequest.class))).thenAnswer(inv -> {
            DriverLeaveRequest entity = inv.getArgument(0);
            if (entity.getId() == null) {
                entity.setId(leaveId);
            }
            return entity;
        });

        DriverLeaveResponse submitted = service.requestLeave(
                driverUserId,
                new DriverLeaveRequestDto(start, end, "Family function in hometown"));

        assertThat(submitted.id()).isEqualTo(leaveId);
        assertThat(submitted.status()).isEqualTo("PENDING");
        assertThat(submitted.driverName()).isEqualTo("Rohan Sharma");
        verify(notificationService).create(
                eq(operatorUserId),
                isNull(),
                eq("DRIVER_LEAVE_REQUESTED"),
                eq("Driver leave request"),
                contains("Rohan Sharma"),
                any());

        DriverLeaveRequest stored = new DriverLeaveRequest();
        stored.setId(leaveId);
        stored.setDriverId(driverId);
        stored.setOperatorId(operatorId);
        stored.setStartDate(start);
        stored.setEndDate(end);
        stored.setReason("Family function in hometown");
        stored.setStatus("PENDING");
        stored.setCreatedAt(Instant.now());

        when(operatorContextService.requireVerifiedOperator(operatorUserId)).thenReturn(operator);
        when(leaveRepository.findByIdAndOperatorId(leaveId, operatorId)).thenReturn(Optional.of(stored));
        when(driverRepository.findById(driverId)).thenReturn(Optional.of(driver));

        DriverLeaveResponse decided = service.decideLeave(
                operatorUserId,
                leaveId,
                new DriverLeaveDecisionRequest("APPROVED", "Relief driver assigned"));

        assertThat(decided.status()).isEqualTo("APPROVED");
        assertThat(decided.operatorNote()).isEqualTo("Relief driver assigned");
        verify(notificationService).create(
                eq(driverUserId),
                isNull(),
                eq("DRIVER_LEAVE_DECIDED"),
                eq("Leave request approved"),
                contains("Relief driver assigned"),
                any());
    }

    @Test
    void driverCannotFileGrievanceForUnassignedTrip() {
        UUID otherTripId = UUID.randomUUID();
        when(driverContextService.requireDriver(driverUserId)).thenReturn(driver);
        when(tripRepository.findByIdAndDriverId(otherTripId, driverId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.submitGrievance(
                driverUserId,
                new DriverGrievanceRequest(
                        otherTripId,
                        "VEHICLE_CONDITION",
                        "Brake noise",
                        "Loud grinding noise during highway descent")))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).code()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    void driverCanSubmitGrievanceAndOperatorCanResolve() {
        UUID tripId = UUID.randomUUID();
        UUID routeId = UUID.randomUUID();
        UUID grievanceId = UUID.randomUUID();

        Trip trip = new Trip();
        trip.setId(tripId);
        trip.setRouteId(routeId);
        trip.setDriverId(driverId);
        trip.setOperatorId(operatorId);
        trip.setServiceDate(LocalDate.now(ZoneOffset.UTC).plusDays(1));

        Route route = new Route();
        route.setId(routeId);
        route.setCode("PN-01");
        route.setName("Pune to Nashik");

        when(driverContextService.requireDriver(driverUserId)).thenReturn(driver);
        when(tripRepository.findByIdAndDriverId(tripId, driverId)).thenReturn(Optional.of(trip));
        when(appUserRepository.findById(driverUserId)).thenReturn(Optional.of(driverUser));
        when(routeRepository.findById(routeId)).thenReturn(Optional.of(route));
        when(busOperatorRepository.findById(operatorId)).thenReturn(Optional.of(operator));
        when(grievanceRepository.saveAndFlush(any(DriverGrievance.class))).thenAnswer(inv -> {
            DriverGrievance entity = inv.getArgument(0);
            if (entity.getId() == null) {
                entity.setId(grievanceId);
            }
            return entity;
        });

        DriverGrievanceResponse created = service.submitGrievance(
                driverUserId,
                new DriverGrievanceRequest(
                        tripId,
                        "SCHEDULE_ISSUE",
                        "Tight turnaround",
                        "Only 10 minutes turnaround at Nashik terminal"));

        assertThat(created.id()).isEqualTo(grievanceId);
        assertThat(created.status()).isEqualTo("OPEN");
        assertThat(created.routeCode()).isEqualTo("PN-01");
        verify(notificationService).create(
                eq(operatorUserId),
                eq(tripId),
                eq("DRIVER_GRIEVANCE_SUBMITTED"),
                contains("Tight turnaround"),
                contains("PN-01"),
                any());

        DriverGrievance stored = new DriverGrievance();
        stored.setId(grievanceId);
        stored.setDriverId(driverId);
        stored.setOperatorId(operatorId);
        stored.setTripId(tripId);
        stored.setCategory("SCHEDULE_ISSUE");
        stored.setSubject("Tight turnaround");
        stored.setDescription("Only 10 minutes turnaround at Nashik terminal");
        stored.setStatus("OPEN");
        stored.setCreatedAt(Instant.now());

        when(operatorContextService.requireVerifiedOperator(operatorUserId)).thenReturn(operator);
        when(grievanceRepository.findByIdAndOperatorId(grievanceId, operatorId)).thenReturn(Optional.of(stored));
        when(driverRepository.findById(driverId)).thenReturn(Optional.of(driver));
        when(tripRepository.findById(tripId)).thenReturn(Optional.of(trip));

        DriverGrievanceResponse resolved = service.updateGrievanceStatus(
                operatorUserId,
                grievanceId,
                new DriverGrievanceStatusRequest("RESOLVED", "Added 20 minute buffer"));

        assertThat(resolved.status()).isEqualTo("RESOLVED");
        assertThat(resolved.resolutionNote()).isEqualTo("Added 20 minute buffer");
        verify(notificationService).create(
                eq(driverUserId),
                eq(tripId),
                eq("DRIVER_GRIEVANCE_UPDATED"),
                eq("Grievance resolved"),
                contains("Added 20 minute buffer"),
                any());
    }
}
