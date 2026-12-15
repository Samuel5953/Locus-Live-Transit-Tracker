package com.smartbus.server.planner.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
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
import com.smartbus.server.identity.domain.BusOperator;
import com.smartbus.server.identity.infrastructure.BusOperatorRepository;
import com.smartbus.server.planner.api.dto.JourneyLegResponse;
import com.smartbus.server.planner.api.dto.JourneyPlanResponse;
import com.smartbus.server.planner.domain.JourneyGraph;
import com.smartbus.server.planner.domain.JourneyLeg;
import com.smartbus.server.planner.domain.JourneyPath;
import com.smartbus.server.planner.domain.RouteLine;
import com.smartbus.server.planner.domain.StopCall;
import com.smartbus.server.shared.validation.DateValidation;
import com.smartbus.server.trips.domain.Trip;
import com.smartbus.server.trips.infrastructure.SeatInventoryRepository;
import com.smartbus.server.trips.infrastructure.TripRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JourneyPlannerService {

    private static final List<String> SEARCHABLE_TRIP_STATUSES = List.of("SCHEDULED", "IN_PROGRESS");

    private final RouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;
    private final ScheduleRepository scheduleRepository;
    private final TripRepository tripRepository;
    private final BusRepository busRepository;
    private final BusStopRepository busStopRepository;
    private final BusOperatorRepository busOperatorRepository;
    private final SeatInventoryRepository seatInventoryRepository;
    private final int minTransferMinutes;
    private final int maxTransferWaitMinutes;
    private final int maxTransfers;
    private final int maxResults;

    public JourneyPlannerService(
            RouteRepository routeRepository,
            RouteStopRepository routeStopRepository,
            ScheduleRepository scheduleRepository,
            TripRepository tripRepository,
            BusRepository busRepository,
            BusStopRepository busStopRepository,
            BusOperatorRepository busOperatorRepository,
            SeatInventoryRepository seatInventoryRepository,
            @Value("${planner.min-transfer-minutes:5}") int minTransferMinutes,
            @Value("${planner.max-transfer-wait-minutes:120}") int maxTransferWaitMinutes,
            @Value("${planner.max-transfers:1}") int maxTransfers,
            @Value("${planner.max-results:20}") int maxResults) {
        this.routeRepository = routeRepository;
        this.routeStopRepository = routeStopRepository;
        this.scheduleRepository = scheduleRepository;
        this.tripRepository = tripRepository;
        this.busRepository = busRepository;
        this.busStopRepository = busStopRepository;
        this.busOperatorRepository = busOperatorRepository;
        this.seatInventoryRepository = seatInventoryRepository;
        this.minTransferMinutes = minTransferMinutes;
        this.maxTransferWaitMinutes = maxTransferWaitMinutes;
        this.maxTransfers = maxTransfers;
        this.maxResults = maxResults;
    }

    @Transactional(readOnly = true)
    public List<JourneyPlanResponse> plan(
            UUID originStopId,
            UUID destinationStopId,
            LocalDate date,
            Integer requestedTransfers) {
        if (originStopId == null || destinationStopId == null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "Origin and destination stops are required");
        }
        if (originStopId.equals(destinationStopId)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "Origin and destination stops must differ");
        }

        DateValidation.validateSearchDate(date);
        LocalDate serviceDate = date == null ? LocalDate.now() : date;
        List<Route> routes = routeRepository.findAll().stream()
                .filter(Route::isActive)
                .toList();
        if (routes.isEmpty()) {
            return List.of();
        }

        Map<UUID, List<RouteStop>> routeStops = routeStopRepository
                .findAllByRouteIdInOrderByRouteIdAscStopSequenceAsc(
                        routes.stream().map(Route::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(RouteStop::getRouteId));

        Set<UUID> stopIds = routeStops.values().stream()
                .flatMap(List::stream)
                .map(RouteStop::getStopId)
                .collect(Collectors.toSet());
        stopIds.add(originStopId);
        stopIds.add(destinationStopId);
        Map<UUID, BusStop> stops = busStopRepository.findAllById(stopIds).stream()
                .collect(Collectors.toMap(BusStop::getId, Function.identity()));

        List<Trip> trips = tripRepository.findAllByRouteIdInAndServiceDateAndStatusIn(
                routes.stream().map(Route::getId).toList(),
                serviceDate,
                SEARCHABLE_TRIP_STATUSES);
        if (trips.isEmpty()) {
            return List.of();
        }

        Map<UUID, Schedule> schedules = scheduleRepository.findAllById(tripScheduleIds(trips)).stream()
                .collect(Collectors.toMap(Schedule::getId, Function.identity()));
        Map<UUID, Bus> buses = busRepository.findAllById(tripBusIds(trips)).stream()
                .collect(Collectors.toMap(Bus::getId, Function.identity()));
        Map<UUID, BusOperator> operators = busOperatorRepository.findAllById(routes.stream()
                        .map(Route::getOperatorId)
                        .collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(BusOperator::getId, Function.identity()));
        Map<UUID, Route> routeById = routes.stream()
                .collect(Collectors.toMap(Route::getId, Function.identity()));

        List<RouteLine> lines = new ArrayList<>();
        for (Trip trip : trips) {
            Route route = routeById.get(trip.getRouteId());
            if (route == null) {
                continue;
            }
            List<RouteStop> ordered = routeStops.getOrDefault(route.getId(), List.of());
            if (ordered.size() < 2) {
                continue;
            }
            List<StopCall> calls = new ArrayList<>();
            boolean complete = true;
            for (RouteStop routeStop : ordered) {
                BusStop stop = stops.get(routeStop.getStopId());
                if (stop == null) {
                    complete = false;
                    break;
                }
                Instant callTime = interpolate(
                        trip.getPlannedDeparture(),
                        trip.getPlannedArrival(),
                        fraction(route, routeStop.getDistanceFromOriginKm()));
                calls.add(new StopCall(
                        stop.getId(),
                        stop.getCode(),
                        stop.getName(),
                        routeStop.getStopSequence(),
                        routeStop.getDistanceFromOriginKm(),
                        callTime,
                        callTime));
            }
            if (!complete) {
                continue;
            }
            Schedule schedule = trip.getScheduleId() == null ? null : schedules.get(trip.getScheduleId());
            Bus bus = buses.get(trip.getBusId());
            BusOperator operator = operators.get(route.getOperatorId());
            lines.add(new RouteLine(
                    trip.getId(),
                    route.getId(),
                    route.getCode(),
                    route.getName(),
                    operator == null ? null : operator.getCompanyName(),
                    bus == null ? null : bus.getRegistrationNumber(),
                    schedule == null ? null : schedule.getFareAmount(),
                    schedule == null ? null : schedule.getCurrency(),
                    seatInventoryRepository.countByTripIdAndStatus(trip.getId(), "AVAILABLE"),
                    List.copyOf(calls)));
        }

        int transfers = Math.max(0, Math.min(requestedTransfers == null ? maxTransfers : requestedTransfers, maxTransfers));
        JourneyGraph graph = new JourneyGraph(lines, minTransferMinutes, maxTransferWaitMinutes);
        Instant earliestDeparture = serviceDate.equals(LocalDate.now()) ? Instant.now().minusSeconds(300) : null;
        return graph.plan(originStopId, destinationStopId, transfers).stream()
                .filter(path -> earliestDeparture == null || !path.departureAt().isBefore(earliestDeparture))
                .limit(maxResults)
                .map(this::toResponse)
                .toList();
    }

    private JourneyPlanResponse toResponse(JourneyPath path) {
        return new JourneyPlanResponse(
                path.legs().stream().map(this::toResponse).toList(),
                path.transfers(),
                path.departureAt(),
                path.arrivalAt(),
                path.durationSeconds(),
                path.totalFare(),
                path.currency());
    }

    private JourneyLegResponse toResponse(JourneyLeg leg) {
        return new JourneyLegResponse(
                leg.tripId(),
                leg.routeId(),
                leg.routeCode(),
                leg.routeName(),
                leg.operatorName(),
                leg.busRegistration(),
                leg.originStopId(),
                leg.originStopCode(),
                leg.originStopName(),
                leg.destinationStopId(),
                leg.destinationStopCode(),
                leg.destinationStopName(),
                leg.departureAt(),
                leg.arrivalAt(),
                leg.fareAmount(),
                leg.currency(),
                leg.availableSeats());
    }

    private double fraction(Route route, BigDecimal distanceFromOriginKm) {
        if (route.getDistanceKm() == null || route.getDistanceKm().signum() == 0) {
            return 0;
        }
        return distanceFromOriginKm.doubleValue() / route.getDistanceKm().doubleValue();
    }

    private Instant interpolate(Instant departure, Instant arrival, double fraction) {
        double clamped = Math.max(0, Math.min(1, fraction));
        long totalMillis = Duration.between(departure, arrival).toMillis();
        return departure.plusMillis(Math.round(totalMillis * clamped));
    }

    private Collection<UUID> tripScheduleIds(List<Trip> trips) {
        return trips.stream()
                .map(Trip::getScheduleId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
    }

    private Collection<UUID> tripBusIds(List<Trip> trips) {
        return trips.stream().map(Trip::getBusId).collect(Collectors.toSet());
    }
}
