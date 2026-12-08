package com.smartbus.server.analytics.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.analytics.api.dto.AnalyticsSummaryResponse;
import com.smartbus.server.analytics.api.dto.RouteAnalyticsResponse;
import com.smartbus.server.booking.domain.Booking;
import com.smartbus.server.booking.domain.Payment;
import com.smartbus.server.booking.domain.Refund;
import com.smartbus.server.booking.infrastructure.BookingRepository;
import com.smartbus.server.booking.infrastructure.PaymentRepository;
import com.smartbus.server.booking.infrastructure.RefundRepository;
import com.smartbus.server.feedback.domain.PassengerFeedback;
import com.smartbus.server.feedback.infrastructure.PassengerFeedbackRepository;
import com.smartbus.server.fleet.domain.Route;
import com.smartbus.server.fleet.infrastructure.RouteRepository;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.trips.domain.OccupancyRecord;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.OccupancyRecordRepository;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsService {

    private static final Set<String> PAID_STATUSES = Set.of("SUCCEEDED", "PARTIALLY_REFUNDED", "REFUNDED");
    private static final Duration ON_TIME_GRACE = Duration.ofMinutes(5);

    private final TripRepository tripRepository;
    private final RouteRepository routeRepository;
    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final PassengerFeedbackRepository feedbackRepository;
    private final OccupancyRecordRepository occupancyRecordRepository;
    private final OperatorContextService operatorContextService;

    public AnalyticsService(
            TripRepository tripRepository,
            RouteRepository routeRepository,
            BookingRepository bookingRepository,
            PaymentRepository paymentRepository,
            RefundRepository refundRepository,
            PassengerFeedbackRepository feedbackRepository,
            OccupancyRecordRepository occupancyRecordRepository,
            OperatorContextService operatorContextService) {
        this.tripRepository = tripRepository;
        this.routeRepository = routeRepository;
        this.bookingRepository = bookingRepository;
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.feedbackRepository = feedbackRepository;
        this.occupancyRecordRepository = occupancyRecordRepository;
        this.operatorContextService = operatorContextService;
    }

    @Transactional(readOnly = true)
    public AnalyticsSummaryResponse summary(UUID userId, LocalDate from, LocalDate to) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        if (start.isAfter(end)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Start date must not be after end date");
        }
        List<Trip> trips = trips(operator.getId(), start, end);
        Snapshot snapshot = snapshot(trips);
        return new AnalyticsSummaryResponse(
                start,
                end,
                trips.size(),
                snapshot.completedTrips(),
                snapshot.cancelledTrips(),
                snapshot.confirmedBookings(),
                snapshot.passengers(),
                snapshot.grossRevenue(),
                snapshot.refundedAmount(),
                snapshot.netRevenue(),
                snapshot.averageRating(),
                snapshot.feedbackCount(),
                snapshot.averageOccupancy(),
                snapshot.onTimeRate());
    }

    @Transactional(readOnly = true)
    public List<RouteAnalyticsResponse> routes(UUID userId, LocalDate from, LocalDate to) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        if (start.isAfter(end)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Start date must not be after end date");
        }
        List<Trip> trips = trips(operator.getId(), start, end);
        Map<UUID, List<Trip>> byRoute = trips.stream().collect(Collectors.groupingBy(Trip::getRouteId));
        Map<UUID, Route> routes = routeRepository.findAllById(byRoute.keySet()).stream()
                .collect(Collectors.toMap(Route::getId, route -> route));
        return byRoute.entrySet().stream()
                .map(entry -> {
                    Route route = routes.get(entry.getKey());
                    Snapshot snapshot = snapshot(entry.getValue());
                    return new RouteAnalyticsResponse(
                            entry.getKey(),
                            route == null ? null : route.getCode(),
                            route == null ? null : route.getName(),
                            entry.getValue().size(),
                            snapshot.confirmedBookings(),
                            snapshot.passengers(),
                            snapshot.netRevenue(),
                            snapshot.averageRating(),
                            snapshot.averageOccupancy());
                })
                .sorted(Comparator.comparing(RouteAnalyticsResponse::revenue).reversed())
                .toList();
    }

    private List<Trip> trips(UUID operatorId, LocalDate start, LocalDate end) {
        Instant from = start.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = end.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().minusNanos(1);
        return tripRepository.findAllByOperatorIdAndPlannedDepartureBetween(operatorId, from, to);
    }

    private Snapshot snapshot(List<Trip> trips) {
        if (trips.isEmpty()) {
            return Snapshot.empty();
        }
        List<UUID> tripIds = trips.stream().map(Trip::getId).toList();
        List<Booking> bookings = bookingRepository.findAllByTripIdIn(tripIds);
        List<Booking> confirmed = bookings.stream()
                .filter(booking -> "CONFIRMED".equals(booking.getStatus()))
                .toList();
        List<UUID> bookingIds = bookings.stream().map(Booking::getId).toList();
        List<Payment> payments = bookingIds.isEmpty() ? List.of() : paymentRepository.findAllByBookingIdIn(bookingIds);
        List<Refund> refunds = bookingIds.isEmpty() ? List.of() : refundRepository.findAllByBookingIdIn(bookingIds);
        List<PassengerFeedback> feedback = feedbackRepository.findAllByTripIdInOrderByCreatedAtDesc(tripIds);
        List<OccupancyRecord> occupancy = occupancyRecordRepository.findAllByTripIdIn(tripIds);

        BigDecimal gross = payments.stream()
                .filter(payment -> PAID_STATUSES.contains(payment.getStatus()))
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal refunded = refunds.stream()
                .filter(refund -> "SUCCEEDED".equals(refund.getStatus()))
                .map(Refund::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long completed = trips.stream().filter(trip -> "COMPLETED".equals(trip.getStatus())).count();
        long cancelled = trips.stream().filter(trip -> "CANCELLED".equals(trip.getStatus())).count();
        long onTime = trips.stream()
                .filter(trip -> "COMPLETED".equals(trip.getStatus()))
                .filter(trip -> trip.getActualArrival() != null)
                .filter(trip -> !trip.getActualArrival().isAfter(trip.getPlannedArrival().plus(ON_TIME_GRACE)))
                .count();
        double averageRating = feedback.stream().mapToInt(PassengerFeedback::getRating).average().orElse(0);
        double averageOccupancy = occupancy.stream().mapToInt(OccupancyRecord::getPassengerCount).average().orElse(0);
        return new Snapshot(
                completed,
                cancelled,
                confirmed.size(),
                confirmed.stream().mapToLong(Booking::getPassengerCount).sum(),
                gross,
                refunded,
                gross.subtract(refunded),
                round(averageRating),
                feedback.size(),
                round(averageOccupancy),
                completed == 0 ? 0 : round(onTime * 100.0 / completed));
    }

    private double round(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private record Snapshot(
            long completedTrips,
            long cancelledTrips,
            long confirmedBookings,
            long passengers,
            BigDecimal grossRevenue,
            BigDecimal refundedAmount,
            BigDecimal netRevenue,
            double averageRating,
            long feedbackCount,
            double averageOccupancy,
            double onTimeRate) {

        static Snapshot empty() {
            return new Snapshot(0, 0, 0, 0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0, 0, 0, 0);
        }
    }
}
