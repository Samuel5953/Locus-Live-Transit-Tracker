package com.smartbus.server.booking.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.booking.api.dto.BookingRequest;
import com.smartbus.server.booking.api.dto.BookingResponse;
import com.smartbus.server.booking.api.dto.BookingSeatResponse;
import com.smartbus.server.booking.api.dto.TicketResponse;
import com.smartbus.server.booking.api.dto.TripSeatResponse;
import com.smartbus.server.booking.domain.Booking;
import com.smartbus.server.booking.domain.BookingSeat;
import com.smartbus.server.booking.domain.Ticket;
import com.smartbus.server.booking.infrastructure.BookingRepository;
import com.smartbus.server.booking.infrastructure.BookingSeatRepository;
import com.smartbus.server.booking.infrastructure.TicketRepository;
import com.smartbus.server.fleet.domain.Bus;
import com.smartbus.server.fleet.domain.BusStop;
import com.smartbus.server.fleet.domain.Route;
import com.smartbus.server.fleet.domain.RouteStop;
import com.smartbus.server.fleet.domain.Schedule;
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
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final List<String> BOOKABLE_STATUSES = List.of("SCHEDULED", "IN_PROGRESS");

    private final BookingRepository bookingRepository;
    private final BookingSeatRepository bookingSeatRepository;
    private final TicketRepository ticketRepository;
    private final TripRepository tripRepository;
    private final RouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;
    private final ScheduleRepository scheduleRepository;
    private final BusRepository busRepository;
    private final BusStopRepository busStopRepository;
    private final SeatInventoryRepository seatInventoryRepository;
    private final AppUserRepository appUserRepository;
    private final AuditService auditService;
    private final TicketSigningService signingService;
    private final TicketQrCodec qrCodec;
    private final long seatLockSeconds;
    private final long ticketValidityHours;

    public BookingService(
            BookingRepository bookingRepository,
            BookingSeatRepository bookingSeatRepository,
            TicketRepository ticketRepository,
            TripRepository tripRepository,
            RouteRepository routeRepository,
            RouteStopRepository routeStopRepository,
            ScheduleRepository scheduleRepository,
            BusRepository busRepository,
            BusStopRepository busStopRepository,
            SeatInventoryRepository seatInventoryRepository,
            AppUserRepository appUserRepository,
            AuditService auditService,
            TicketSigningService signingService,
            TicketQrCodec qrCodec,
            @Value("${booking.seat-lock-seconds:300}") long seatLockSeconds,
            @Value("${booking.ticket.validity-hours:6}") long ticketValidityHours) {
        this.bookingRepository = bookingRepository;
        this.bookingSeatRepository = bookingSeatRepository;
        this.ticketRepository = ticketRepository;
        this.tripRepository = tripRepository;
        this.routeRepository = routeRepository;
        this.routeStopRepository = routeStopRepository;
        this.scheduleRepository = scheduleRepository;
        this.busRepository = busRepository;
        this.busStopRepository = busStopRepository;
        this.seatInventoryRepository = seatInventoryRepository;
        this.appUserRepository = appUserRepository;
        this.auditService = auditService;
        this.signingService = signingService;
        this.qrCodec = qrCodec;
        this.seatLockSeconds = seatLockSeconds;
        this.ticketValidityHours = ticketValidityHours;
    }

    @Transactional
    public BookingResponse create(UUID userId, BookingRequest request) {
        requireUser(userId);
        Trip trip = tripRepository.findById(request.tripId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Trip not found"));
        if (!BOOKABLE_STATUSES.contains(trip.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "Trip is not bookable");
        }
        if (trip.getServiceDate() != null && trip.getServiceDate().isBefore(LocalDate.now(ZoneOffset.UTC))) {
            throw new BusinessException(ErrorCode.CONFLICT, "Cannot book a trip on a past date");
        }
        Route route = routeRepository.findById(trip.getRouteId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Route not found"));
        List<RouteStop> routeStops = routeStopRepository.findAllByRouteIdOrderByStopSequence(route.getId());
        RouteStop boarding = findStop(routeStops, request.boardingStopId());
        RouteStop alighting = findStop(routeStops, request.alightingStopId());
        if (boarding == null || alighting == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Boarding or alighting stop is not on this route");
        }
        if (boarding.getStopSequence() >= alighting.getStopSequence()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "Alighting stop must come after the boarding stop");
        }

        Bus bus = busRepository.findById(trip.getBusId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Bus not found"));
        List<String> seatNumbers = normalizeSeats(request.seatNumbers());
        validateSeats(bus, seatNumbers, request.passengerCount());

        Schedule schedule = trip.getScheduleId() == null
                ? null
                : scheduleRepository.findById(trip.getScheduleId()).orElse(null);
        BigDecimal farePerPassenger = schedule == null || schedule.getFareAmount() == null
                ? BigDecimal.ZERO
                : schedule.getFareAmount();
        BigDecimal totalFare = farePerPassenger
                .multiply(BigDecimal.valueOf(request.passengerCount()))
                .setScale(2, RoundingMode.HALF_UP);

        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(seatLockSeconds);

        Booking booking = new Booking();
        booking.setReference(reference());
        booking.setUserId(userId);
        booking.setTripId(trip.getId());
        booking.setBoardingStopId(boarding.getStopId());
        booking.setAlightingStopId(alighting.getStopId());
        booking.setPassengerCount(request.passengerCount());
        booking.setFareAmount(totalFare);
        booking.setCurrency(schedule == null ? "INR" : schedule.getCurrency());
        booking.setStatus("PENDING_PAYMENT");
        booking.setExpiresAt(expiresAt);
        booking.setCreatedAt(now);
        booking.setUpdatedAt(now);
        Booking saved = bookingRepository.saveAndFlush(booking);

        for (String seatNumber : seatNumbers) {
            SeatInventory seat = seatInventoryRepository.lockByTripIdAndSeatNumber(trip.getId(), seatNumber)
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Seat not found"));
            if (!"AVAILABLE".equals(seat.getStatus())) {
                throw new BusinessException(ErrorCode.SEAT_UNAVAILABLE, "Seat " + seatNumber + " is unavailable");
            }
            seat.setStatus("BLOCKED");
            seat.setLockedUntil(expiresAt);
            seatInventoryRepository.save(seat);

            BookingSeat bookingSeat = new BookingSeat();
            bookingSeat.setBookingId(saved.getId());
            bookingSeat.setTripId(trip.getId());
            bookingSeat.setSeatNumber(seatNumber);
            bookingSeat.setFareAmount(farePerPassenger);
            bookingSeat.setCreatedAt(now);
            bookingSeatRepository.save(bookingSeat);
        }
        bookingSeatRepository.flush();

        auditService.record(userId, "BOOKING_CREATED", "BOOKING", saved.getId(),
                Map.of("tripId", trip.getId().toString(), "seats", seatNumbers.size()), null);
        return toResponse(saved);
    }

    @Transactional
    public BookingResponse confirm(UUID userId, UUID bookingId) {
        Booking booking = findOwned(userId, bookingId);
        if ("CONFIRMED".equals(booking.getStatus())) {
            return toResponse(booking);
        }
        if (!"PENDING_PAYMENT".equals(booking.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "Booking cannot be confirmed");
        }
        Instant now = Instant.now();
        if (booking.getExpiresAt() != null && !booking.getExpiresAt().isAfter(now)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Booking lock has expired");
        }

        Trip trip = tripRepository.findById(booking.getTripId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Trip not found"));
        List<BookingSeat> seats = bookingSeatRepository.findAllByBookingId(booking.getId());
        for (BookingSeat bookingSeat : seats) {
            SeatInventory seat = seatInventoryRepository
                    .lockByTripIdAndSeatNumber(bookingSeat.getTripId(), bookingSeat.getSeatNumber())
                    .orElseThrow(() -> new BusinessException(ErrorCode.SEAT_UNAVAILABLE, "Seat lock was lost"));
            if (!"BLOCKED".equals(seat.getStatus())
                    || seat.getLockedUntil() == null
                    || !seat.getLockedUntil().isAfter(now)) {
                throw new BusinessException(ErrorCode.SEAT_UNAVAILABLE,
                        "Seat " + bookingSeat.getSeatNumber() + " lock has expired");
            }
            seat.setStatus("BOOKED");
            seat.setLockedUntil(null);
            seatInventoryRepository.save(seat);
        }

        booking.setStatus("CONFIRMED");
        booking.setUpdatedAt(now);
        Booking saved = bookingRepository.saveAndFlush(booking);

        AppUser user = requireUser(booking.getUserId());
        issueTickets(saved, user, trip, seats, now);
        auditService.record(userId, "BOOKING_CONFIRMED", "BOOKING", bookingId,
                Map.of("tickets", 1, "passengers", booking.getPassengerCount()), null);
        return toResponse(saved);
    }

    @Transactional
    public BookingResponse cancel(UUID userId, UUID bookingId, String reason) {
        Booking booking = findOwned(userId, bookingId);
        if ("CANCELLED".equals(booking.getStatus())) {
            return toResponse(booking);
        }
        if (!"PENDING_PAYMENT".equals(booking.getStatus()) && !"CONFIRMED".equals(booking.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "Booking cannot be cancelled");
        }
        Instant now = Instant.now();
        releaseSeats(booking);
        for (Ticket ticket : ticketRepository.findAllByBookingId(bookingId)) {
            if (!"USED".equals(ticket.getStatus())) {
                ticket.setStatus("CANCELLED");
                ticketRepository.save(ticket);
            }
        }
        booking.setStatus("CANCELLED");
        booking.setCancelledAt(now);
        booking.setCancellationReason(reason == null || reason.isBlank() ? "Passenger cancelled" : reason);
        booking.setUpdatedAt(now);
        Booking saved = bookingRepository.saveAndFlush(booking);
        auditService.record(userId, "BOOKING_CANCELLED", "BOOKING", bookingId, Map.of(), null);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> list(UUID userId) {
        return bookingRepository.findAllByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public BookingResponse get(UUID userId, UUID bookingId) {
        return toResponse(findOwned(userId, bookingId));
    }

    @Transactional(readOnly = true)
    public List<TripSeatResponse> seatsForTrip(UUID tripId) {
        tripRepository.findById(tripId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Trip not found"));
        return seatInventoryRepository.findAllByTripIdOrderBySeatNumber(tripId).stream()
                .map(seat -> new TripSeatResponse(seat.getSeatNumber(), seat.getSeatType(), seat.getStatus()))
                .toList();
    }

    @Scheduled(fixedDelayString = "${booking.lock-sweep-ms:30000}")
    @Transactional
    public void releaseExpiredLocks() {
        Instant now = Instant.now();
        for (Booking booking : bookingRepository.findAllByStatusAndExpiresAtBefore("PENDING_PAYMENT", now)) {
            expire(booking, now);
        }
        for (SeatInventory seat : seatInventoryRepository.findAllByStatusAndLockedUntilBefore("BLOCKED", now)) {
            seat.setStatus("AVAILABLE");
            seat.setLockedUntil(null);
            seatInventoryRepository.save(seat);
        }
    }

    private void expire(Booking booking, Instant now) {
        releaseSeats(booking);
        booking.setStatus("EXPIRED");
        booking.setUpdatedAt(now);
        bookingRepository.save(booking);
    }

    private void releaseSeats(Booking booking) {
        List<BookingSeat> bookingSeats = bookingSeatRepository.findAllByBookingId(booking.getId());
        for (BookingSeat bookingSeat : bookingSeats) {
            seatInventoryRepository
                    .lockByTripIdAndSeatNumber(bookingSeat.getTripId(), bookingSeat.getSeatNumber())
                    .ifPresent(seat -> {
                        if ("BLOCKED".equals(seat.getStatus()) || "BOOKED".equals(seat.getStatus())) {
                            seat.setStatus("AVAILABLE");
                            seat.setLockedUntil(null);
                            seatInventoryRepository.save(seat);
                        }
                    });
        }
        bookingSeatRepository.deleteAll(bookingSeats);
        bookingSeatRepository.flush();
    }

    private void issueTickets(Booking booking, AppUser user, Trip trip, List<BookingSeat> seats, Instant now) {
        if (!ticketRepository.findAllByBookingId(booking.getId()).isEmpty()) {
            return;
        }
        String seatSummary = seats.isEmpty()
                ? null
                : seats.stream()
                        .map(BookingSeat::getSeatNumber)
                        .sorted(Comparator
                                .comparingInt(String::length)
                                .thenComparing(Comparator.naturalOrder()))
                        .collect(Collectors.joining(", "));
        createTicket(booking, user, trip, seatSummary, now);
    }

    private Ticket createTicket(Booking booking, AppUser user, Trip trip, String seatNumber, Instant now) {
        Instant baseExpiry = trip.getPlannedArrival() == null ? now : trip.getPlannedArrival();
        Instant expiresAt = baseExpiry.plusSeconds(ticketValidityHours * 3600L);
        if (expiresAt.isBefore(now)) {
            expiresAt = now.plusSeconds(ticketValidityHours * 3600L);
        }

        Ticket ticket = new Ticket();
        ticket.setBookingId(booking.getId());
        ticket.setTripId(trip.getId());
        ticket.setPassengerName(user.getFullName());
        ticket.setSeatNumber(seatNumber);
        ticket.setBoardingStopId(booking.getBoardingStopId());
        ticket.setAlightingStopId(booking.getAlightingStopId());
        ticket.setQrNonce(nonce());
        ticket.setSignature("");
        ticket.setStatus("VALID");
        ticket.setIssuedAt(now);
        ticket.setExpiresAt(expiresAt);
        Ticket saved = ticketRepository.saveAndFlush(ticket);

        TicketQrData data = qrData(saved);
        saved.setSignature(signingService.sign(data.canonical()));
        return ticketRepository.saveAndFlush(saved);
    }

    private BookingResponse toResponse(Booking booking) {
        Trip trip = tripRepository.findById(booking.getTripId()).orElse(null);
        Route route = trip == null ? null : routeRepository.findById(trip.getRouteId()).orElse(null);
        List<BookingSeatResponse> seats = bookingSeatRepository.findAllByBookingId(booking.getId()).stream()
                .map(seat -> new BookingSeatResponse(seat.getSeatNumber(), seat.getFareAmount()))
                .toList();
        List<TicketResponse> tickets = ticketRepository.findAllByBookingId(booking.getId()).stream()
                .map(this::toTicketResponse)
                .toList();
        return new BookingResponse(
                booking.getId(),
                booking.getReference(),
                booking.getStatus(),
                booking.getTripId(),
                route == null ? null : route.getId(),
                route == null ? null : route.getCode(),
                route == null ? null : route.getName(),
                booking.getBoardingStopId(),
                stopName(booking.getBoardingStopId()),
                booking.getAlightingStopId(),
                stopName(booking.getAlightingStopId()),
                booking.getPassengerCount(),
                booking.getFareAmount(),
                booking.getCurrency(),
                booking.getExpiresAt(),
                booking.getCreatedAt(),
                seats,
                tickets);
    }

    private TicketResponse toTicketResponse(Ticket ticket) {
        String qrCode = ticket.getSignature() == null
                ? null
                : qrCodec.encode(qrData(ticket), ticket.getSignature());
        return new TicketResponse(
                ticket.getId(),
                ticket.getSeatNumber(),
                ticket.getPassengerName(),
                qrCode,
                ticket.getQrNonce(),
                ticket.getStatus(),
                ticket.getIssuedAt(),
                ticket.getExpiresAt());
    }

    private TicketQrData qrData(Ticket ticket) {
        return new TicketQrData(
                ticket.getId(),
                ticket.getBookingId(),
                ticket.getTripId(),
                ticket.getSeatNumber(),
                ticket.getBoardingStopId(),
                ticket.getAlightingStopId(),
                ticket.getQrNonce(),
                ticket.getIssuedAt(),
                ticket.getExpiresAt());
    }

    private String stopName(UUID stopId) {
        return busStopRepository.findById(stopId)
                .map(BusStop::getName)
                .orElse(null);
    }

    private Booking findOwned(UUID userId, UUID bookingId) {
        return bookingRepository.findByIdAndUserId(bookingId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Booking not found"));
    }

    private AppUser requireUser(UUID userId) {
        return appUserRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "User not found"));
    }

    private RouteStop findStop(List<RouteStop> routeStops, UUID stopId) {
        return routeStops.stream()
                .filter(stop -> stop.getStopId().equals(stopId))
                .findFirst()
                .orElse(null);
    }

    private List<String> normalizeSeats(List<String> seatNumbers) {
        if (seatNumbers == null) {
            return List.of();
        }
        List<String> normalized = seatNumbers.stream()
                .filter(seat -> seat != null && !seat.isBlank())
                .map(String::trim)
                .toList();
        Set<String> unique = new HashSet<>(normalized);
        if (unique.size() != normalized.size()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Seat numbers must be unique");
        }
        List<String> sorted = new ArrayList<>(normalized);
        sorted.sort(String::compareTo);
        return sorted;
    }

    private void validateSeats(Bus bus, List<String> seatNumbers, int passengerCount) {
        if (bus.isHasReservedSeats()) {
            if (seatNumbers.size() != passengerCount) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                        "Select exactly one seat per passenger");
            }
        } else if (!seatNumbers.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "This bus does not use reserved seats");
        }
    }

    private String reference() {
        String raw = UUID.randomUUID().toString().replace("-", "").toUpperCase();
        return "SB" + raw.substring(0, 10);
    }

    private String nonce() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
