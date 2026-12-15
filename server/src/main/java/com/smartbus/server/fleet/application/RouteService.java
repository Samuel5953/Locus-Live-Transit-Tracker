package com.smartbus.server.fleet.application;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import com.smartbus.server.fleet.api.dto.RouteRequest;
import com.smartbus.server.fleet.api.dto.RouteResponse;
import com.smartbus.server.fleet.api.dto.RouteStopRequest;
import com.smartbus.server.fleet.api.dto.RouteStopResponse;
import com.smartbus.server.fleet.domain.BusStop;
import com.smartbus.server.fleet.domain.Route;
import com.smartbus.server.fleet.domain.RouteStop;
import com.smartbus.server.fleet.infrastructure.BusStopRepository;
import com.smartbus.server.fleet.infrastructure.RouteRepository;
import com.smartbus.server.fleet.infrastructure.RouteStopRepository;
import com.smartbus.server.identity.application.AuditService;
import com.smartbus.server.identity.application.OperatorContextService;
import com.smartbus.server.identity.domain.BusOperator;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RouteService {

    private final RouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;
    private final BusStopRepository busStopRepository;
    private final OperatorContextService operatorContextService;
    private final FleetCleanupHelper fleetCleanupHelper;
    private final AuditService auditService;

    public RouteService(
            RouteRepository routeRepository,
            RouteStopRepository routeStopRepository,
            BusStopRepository busStopRepository,
            OperatorContextService operatorContextService,
            FleetCleanupHelper fleetCleanupHelper,
            AuditService auditService) {
        this.routeRepository = routeRepository;
        this.routeStopRepository = routeStopRepository;
        this.busStopRepository = busStopRepository;
        this.operatorContextService = operatorContextService;
        this.fleetCleanupHelper = fleetCleanupHelper;
        this.auditService = auditService;
    }

    @Transactional
    public RouteResponse create(UUID userId, RouteRequest request) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        Map<UUID, BusStop> stops = stopsById(operator.getId());
        ValidatedRoute validated = validate(request, stops);

        Instant now = Instant.now();
        Route route = new Route();
        route.setOperatorId(operator.getId());
        route.setCode(request.code().trim());
        route.setName(request.name().trim());
        route.setOriginStopId(validated.originStopId());
        route.setDestinationStopId(validated.destinationStopId());
        route.setDistanceKm(validated.distanceKm());
        route.setActive(request.active() == null || request.active());
        route.setCreatedAt(now);
        route.setUpdatedAt(now);
        Route saved = routeRepository.saveAndFlush(route);
        persistStops(saved.getId(), request.stops());
        return toResponse(saved, stops);
    }

    public List<RouteResponse> list(UUID userId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        Map<UUID, BusStop> stops = stopsById(operator.getId());
        return routeRepository.findAllByOperatorId(operator.getId()).stream()
                .map(route -> toResponse(route, stops))
                .toList();
    }

    public RouteResponse get(UUID userId, UUID routeId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        return toResponse(findRoute(operator.getId(), routeId), stopsById(operator.getId()));
    }

    @Transactional
    public RouteResponse update(UUID userId, UUID routeId, RouteRequest request) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        Map<UUID, BusStop> stops = stopsById(operator.getId());
        ValidatedRoute validated = validate(request, stops);
        Route route = findRoute(operator.getId(), routeId);

        route.setCode(request.code().trim());
        route.setName(request.name().trim());
        route.setOriginStopId(validated.originStopId());
        route.setDestinationStopId(validated.destinationStopId());
        route.setDistanceKm(validated.distanceKm());
        route.setActive(request.active() == null || request.active());
        route.setUpdatedAt(Instant.now());
        Route saved = routeRepository.saveAndFlush(route);

        routeStopRepository.deleteAllByRouteId(saved.getId());
        routeStopRepository.flush();
        persistStops(saved.getId(), request.stops());
        return toResponse(saved, stops);
    }

    @Transactional
    public void delete(UUID userId, UUID routeId) {
        BusOperator operator = operatorContextService.requireVerifiedOperator(userId);
        Route route = findRoute(operator.getId(), routeId);
        fleetCleanupHelper.deleteRoute(route.getId());
        auditService.record(
                userId,
                "ROUTE_DELETED",
                "ROUTE",
                route.getId(),
                Map.of("code", route.getCode()),
                null);
    }

    private ValidatedRoute validate(RouteRequest request, Map<UUID, BusStop> stops) {
        Set<UUID> seen = new HashSet<>();
        BigDecimal previousDistance = BigDecimal.ZERO;
        for (RouteStopRequest stop : request.stops()) {
            if (!seen.add(stop.stopId())) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Route stops must be unique");
            }
            if (!stops.containsKey(stop.stopId())) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "Stop not found for this operator");
            }
            BigDecimal distance = stop.distanceFromOriginKm() == null
                    ? BigDecimal.ZERO
                    : stop.distanceFromOriginKm();
            if (distance.compareTo(previousDistance) < 0) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                        "Stop distances must be non-decreasing");
            }
            previousDistance = distance;
        }

        UUID origin = request.stops().get(0).stopId();
        UUID destination = request.stops().get(request.stops().size() - 1).stopId();
        if (origin.equals(destination)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "Origin and destination stops must differ");
        }

        BigDecimal distance = request.distanceKm() == null ? previousDistance : request.distanceKm();
        if (distance.compareTo(previousDistance) < 0) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "Route distance cannot be less than the last stop distance");
        }
        return new ValidatedRoute(origin, destination, distance);
    }

    private void persistStops(UUID routeId, List<RouteStopRequest> requests) {
        int sequence = 1;
        for (RouteStopRequest request : requests) {
            RouteStop routeStop = new RouteStop();
            routeStop.setRouteId(routeId);
            routeStop.setStopId(request.stopId());
            routeStop.setStopSequence(sequence++);
            routeStop.setDistanceFromOriginKm(
                    request.distanceFromOriginKm() == null ? BigDecimal.ZERO : request.distanceFromOriginKm());
            routeStop.setDwellSeconds(request.dwellSeconds() == null ? 30 : request.dwellSeconds());
            routeStopRepository.save(routeStop);
        }
        routeStopRepository.flush();
    }

    private Map<UUID, BusStop> stopsById(UUID operatorId) {
        return busStopRepository.findAllByOperatorId(operatorId).stream()
                .collect(Collectors.toMap(BusStop::getId, Function.identity()));
    }

    private Route findRoute(UUID operatorId, UUID routeId) {
        return routeRepository.findByIdAndOperatorId(routeId, operatorId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Route not found"));
    }

    private RouteResponse toResponse(Route route, Map<UUID, BusStop> stops) {
        List<RouteStopResponse> routeStops = routeStopRepository
                .findAllByRouteIdOrderByStopSequence(route.getId())
                .stream()
                .map(routeStop -> {
                    BusStop stop = stops.get(routeStop.getStopId());
                    if (stop == null) {
                        throw new BusinessException(ErrorCode.NOT_FOUND, "Route stop not found");
                    }
                    return new RouteStopResponse(
                            stop.getId(),
                            stop.getCode(),
                            stop.getName(),
                            routeStop.getStopSequence(),
                            routeStop.getDistanceFromOriginKm(),
                            routeStop.getDwellSeconds());
                })
                .toList();

        return new RouteResponse(
                route.getId(),
                route.getCode(),
                route.getName(),
                route.getOriginStopId(),
                route.getDestinationStopId(),
                route.getDistanceKm(),
                route.isActive(),
                routeStops);
    }

    private record ValidatedRoute(UUID originStopId, UUID destinationStopId, BigDecimal distanceKm) {
    }
}
