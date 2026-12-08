package com.smartbus.server.planner.domain;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class JourneyGraph {

    private final List<RouteLine> lines;
    private final int minTransferMinutes;
    private final int maxTransferWaitMinutes;

    public JourneyGraph(List<RouteLine> lines, int minTransferMinutes, int maxTransferWaitMinutes) {
        this.lines = List.copyOf(lines);
        this.minTransferMinutes = minTransferMinutes;
        this.maxTransferWaitMinutes = maxTransferWaitMinutes;
    }

    public List<JourneyPath> plan(UUID originStopId, UUID destinationStopId, int maxTransfers) {
        if (originStopId == null || destinationStopId == null || originStopId.equals(destinationStopId)) {
            return List.of();
        }

        Map<String, JourneyPath> paths = new LinkedHashMap<>();
        for (RouteLine line : lines) {
            JourneyPath direct = direct(line, originStopId, destinationStopId);
            if (direct != null) {
                paths.putIfAbsent(key(direct), direct);
            }
        }

        if (maxTransfers >= 1) {
            for (JourneyPath transfer : transfers(originStopId, destinationStopId)) {
                paths.putIfAbsent(key(transfer), transfer);
            }
        }

        List<JourneyPath> ordered = new ArrayList<>(paths.values());
        ordered.sort(Comparator
                .comparing(JourneyPath::arrivalAt)
                .thenComparingLong(JourneyPath::durationSeconds));
        return ordered;
    }

    private JourneyPath direct(RouteLine line, UUID originStopId, UUID destinationStopId) {
        int originIndex = indexOf(line, originStopId);
        int destinationIndex = indexOf(line, destinationStopId);
        if (originIndex < 0 || destinationIndex <= originIndex) {
            return null;
        }
        return new JourneyPath(List.of(leg(line,
                line.calls().get(originIndex),
                line.calls().get(destinationIndex))));
    }

    private List<JourneyPath> transfers(UUID originStopId, UUID destinationStopId) {
        List<JourneyPath> paths = new ArrayList<>();
        for (RouteLine first : lines) {
            int originIndex = indexOf(first, originStopId);
            if (originIndex < 0) {
                continue;
            }
            for (int transferIndex = originIndex + 1; transferIndex < first.calls().size(); transferIndex++) {
                StopCall transfer = first.calls().get(transferIndex);
                if (transfer.stopId().equals(destinationStopId)) {
                    continue;
                }
                for (RouteLine second : lines) {
                    if (second.tripId().equals(first.tripId())) {
                        continue;
                    }
                    int boardIndex = indexOf(second, transfer.stopId());
                    int destinationIndex = indexOf(second, destinationStopId);
                    if (boardIndex < 0 || destinationIndex <= boardIndex) {
                        continue;
                    }
                    StopCall board = second.calls().get(boardIndex);
                    long waitSeconds = Duration.between(transfer.arrivalAt(), board.departureAt()).getSeconds();
                    if (waitSeconds < minTransferMinutes * 60L
                            || waitSeconds > maxTransferWaitMinutes * 60L) {
                        continue;
                    }
                    paths.add(new JourneyPath(List.of(
                            leg(first, first.calls().get(originIndex), transfer),
                            leg(second, board, second.calls().get(destinationIndex)))));
                }
            }
        }
        return paths;
    }

    private JourneyLeg leg(RouteLine line, StopCall from, StopCall to) {
        return new JourneyLeg(
                line.tripId(),
                line.routeId(),
                line.routeCode(),
                line.routeName(),
                line.operatorName(),
                line.busRegistration(),
                from.stopId(),
                from.stopCode(),
                from.stopName(),
                to.stopId(),
                to.stopCode(),
                to.stopName(),
                from.departureAt(),
                to.arrivalAt(),
                line.fareAmount(),
                line.currency(),
                line.availableSeats());
    }

    private int indexOf(RouteLine line, UUID stopId) {
        for (int index = 0; index < line.calls().size(); index++) {
            if (line.calls().get(index).stopId().equals(stopId)) {
                return index;
            }
        }
        return -1;
    }

    private String key(JourneyPath path) {
        return path.legs().stream()
                .map(leg -> leg.tripId().toString())
                .reduce((left, right) -> left + ":" + right)
                .orElse("");
    }
}
