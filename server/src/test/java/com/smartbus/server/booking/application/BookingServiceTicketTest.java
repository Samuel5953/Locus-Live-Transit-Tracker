package com.smartbus.server.booking.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.booking.api.dto.BookingRequest;
import com.smartbus.server.booking.api.dto.BookingResponse;
import com.smartbus.server.booking.domain.Booking;
import com.smartbus.server.booking.domain.BookingSeat;
import com.smartbus.server.booking.domain.Ticket;
import com.smartbus.server.booking.infrastructure.BookingRepository;
import com.smartbus.server.booking.infrastructure.BookingSeatRepository;
import com.smartbus.server.booking.infrastructure.TicketRepository;
import com.smartbus.server.fleet.domain.BusStop;
import com.smartbus.server.fleet.domain.Route;
import com.smartbus.server.fleet.infrastructure.BusRepository;
import com.smartbus.server.fleet.infrastructure.BusStopRepository;
import com.smartbus.server.fleet.infrastructure.RouteRepository;
import com.smartbus.server.fleet.infrastructure.RouteStopRepository;
import com.smartbus.server.fleet.infrastructure.ScheduleRepository;
import com.smartbus.server.identity.application.AuditService;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import com.smartbus.server.trips.domain.SeatInventory;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.SeatInventoryRepository;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingServiceTicketTest {

    @Mock private BookingRepository bookingRepository;
    @Mock private BookingSeatRepository bookingSeatRepository;
    @Mock private TicketRepository ticketRepository;
    @Mock private TripRepository tripRepository;
    @Mock private RouteRepository routeRepository;
    @Mock private RouteStopRepository routeStopRepository;
    @Mock private ScheduleRepository scheduleRepository;
    @Mock private BusRepository busRepository;
    @Mock private BusStopRepository busStopRepository;
    @Mock private SeatInventoryRepository seatInventoryRepository;
    @Mock private AppUserRepository appUserRepository;
    @Mock private AuditService auditService;

    @Test
    void confirmsMultiSeatBookingWithSingleQrTicket() {
        TicketSigningService signingService = new TicketSigningService("", "");
        TicketQrCodec qrCodec = new TicketQrCodec();
        BookingService bookingService = new BookingService(
                bookingRepository, bookingSeatRepository, ticketRepository, tripRepository,
                routeRepository, routeStopRepository, scheduleRepository, busRepository,
                busStopRepository, seatInventoryRepository, appUserRepository,
                auditService, signingService, qrCodec, 300, 6);

        UUID userId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        UUID routeId = UUID.randomUUID();
        UUID originStopId = UUID.randomUUID();
        UUID destStopId = UUID.randomUUID();
        Instant now = Instant.now();

        Booking booking = new Booking();
        booking.setId(bookingId);
        booking.setReference("SB-MULTI-1");
        booking.setUserId(userId);
        booking.setTripId(tripId);
        booking.setBoardingStopId(originStopId);
        booking.setAlightingStopId(destStopId);
        booking.setPassengerCount(3);
        booking.setFareAmount(new BigDecimal("150.00"));
        booking.setCurrency("INR");
        booking.setStatus("PENDING_PAYMENT");
        booking.setExpiresAt(now.plusSeconds(300));

        Trip trip = new Trip();
        trip.setId(tripId);
        trip.setRouteId(routeId);
        trip.setPlannedArrival(now.plusSeconds(3600));

        Route route = new Route();
        route.setId(routeId);
        route.setCode("RT-01");
        route.setName("Central to Airport");

        BusStop origin = new BusStop();
        origin.setId(originStopId);
        origin.setCode("STP-1");
        origin.setName("Central");

        BusStop dest = new BusStop();
        dest.setId(destStopId);
        dest.setCode("STP-2");
        dest.setName("Airport");

        AppUser user = new AppUser();
        user.setId(userId);
        user.setFullName("Maya Patel");

        List<BookingSeat> bookingSeats = List.of(
                seat(bookingId, tripId, "10"),
                seat(bookingId, tripId, "2"),
                seat(bookingId, tripId, "1"));

        when(bookingRepository.findByIdAndUserId(bookingId, userId)).thenReturn(Optional.of(booking));
        when(tripRepository.findById(tripId)).thenReturn(Optional.of(trip));
        when(routeRepository.findById(routeId)).thenReturn(Optional.of(route));
        when(busStopRepository.findById(originStopId)).thenReturn(Optional.of(origin));
        when(busStopRepository.findById(destStopId)).thenReturn(Optional.of(dest));
        when(bookingSeatRepository.findAllByBookingId(bookingId)).thenReturn(bookingSeats);
        for (String number : List.of("1", "2", "10")) {
            SeatInventory inv = new SeatInventory();
            inv.setTripId(tripId);
            inv.setSeatNumber(number);
            inv.setStatus("BLOCKED");
            inv.setLockedUntil(now.plusSeconds(300));
            when(seatInventoryRepository.lockByTripIdAndSeatNumber(tripId, number)).thenReturn(Optional.of(inv));
        }
        when(bookingRepository.saveAndFlush(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));

        UUID ticketId = UUID.randomUUID();
        Ticket[] storedTicket = new Ticket[1];
        when(ticketRepository.findAllByBookingId(bookingId)).thenAnswer(inv ->
                storedTicket[0] == null ? List.of() : List.of(storedTicket[0]));
        when(ticketRepository.saveAndFlush(any(Ticket.class))).thenAnswer(inv -> {
            Ticket saved = inv.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(ticketId);
            }
            storedTicket[0] = saved;
            return saved;
        });

        BookingResponse response = bookingService.confirm(userId, bookingId);

        assertThat(response.tickets()).hasSize(1);
        assertThat(response.tickets().get(0).seatNumber()).isEqualTo("1, 2, 10");
        assertThat(response.tickets().get(0).qrCode()).isNotBlank();

        ArgumentCaptor<Ticket> ticketCaptor = ArgumentCaptor.forClass(Ticket.class);
        verify(ticketRepository, atLeastOnce()).saveAndFlush(ticketCaptor.capture());
        assertThat(ticketCaptor.getAllValues().stream().map(Ticket::getId).distinct().count()).isEqualTo(1);
    }

    @Test
    void rejectsBookingWhenTripDateIsInThePast() {
        TicketSigningService signingService = new TicketSigningService("", "");
        TicketQrCodec qrCodec = new TicketQrCodec();
        BookingService bookingService = new BookingService(
                bookingRepository, bookingSeatRepository, ticketRepository, tripRepository,
                routeRepository, routeStopRepository, scheduleRepository, busRepository,
                busStopRepository, seatInventoryRepository, appUserRepository,
                auditService, signingService, qrCodec, 300, 6);

        UUID userId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        AppUser user = new AppUser();
        user.setId(userId);
        Trip pastTrip = new Trip();
        pastTrip.setId(tripId);
        pastTrip.setStatus("SCHEDULED");
        pastTrip.setServiceDate(LocalDate.now(ZoneOffset.UTC).minusDays(1));

        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));
        when(tripRepository.findById(tripId)).thenReturn(Optional.of(pastTrip));

        assertThatThrownBy(() -> bookingService.create(
                userId,
                new BookingRequest(tripId, UUID.randomUUID(), UUID.randomUUID(), 1, List.of("1"))))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException business = (BusinessException) ex;
                    assertThat(business.code()).isEqualTo(ErrorCode.CONFLICT);
                    assertThat(business.getMessage()).contains("past date");
                });
    }

    private BookingSeat seat(UUID bookingId, UUID tripId, String seatNumber) {
        BookingSeat seat = new BookingSeat();
        seat.setBookingId(bookingId);
        seat.setTripId(tripId);
        seat.setSeatNumber(seatNumber);
        seat.setFareAmount(new BigDecimal("50.00"));
        return seat;
    }
}
