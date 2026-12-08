package com.smartbus.server.planner;

import com.smartbus.server.planner.domain.JourneyGraph;
import com.smartbus.server.planner.domain.JourneyPath;
import com.smartbus.server.planner.domain.RouteLine;
import com.smartbus.server.planner.domain.StopCall;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JourneyGraphTest {

    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();
    private static final UUID C = UUID.randomUUID();
    private static final UUID D = UUID.randomUUID();
    private static final Instant START = Instant.parse("2026-01-01T08:00:00Z");

    @Test
    void findsDirectJourney() {
        JourneyGraph graph = new JourneyGraph(List.of(line("R1", 0, 60, A, B, C, D)), 5, 120);

        List<JourneyPath> paths = graph.plan(A, D, 1);

        assertThat(paths).hasSize(1);
        assertThat(paths.get(0).transfers()).isZero();
        assertThat(paths.get(0).legs()).hasSize(1);
        assertThat(paths.get(0).arrivalAt()).isEqualTo(START.plusSeconds(3600));
    }

    @Test
    void findsJourneyWithOneTransfer() {
        RouteLine first = line("R1", 0, 30, A, B);
        RouteLine second = line("R2", 35, 60, B, C, D);
        JourneyGraph graph = new JourneyGraph(List.of(first, second), 5, 120);

        List<JourneyPath> paths = graph.plan(A, D, 1);

        assertThat(paths).hasSize(1);
        assertThat(paths.get(0).transfers()).isEqualTo(1);
        assertThat(paths.get(0).legs()).hasSize(2);
        assertThat(paths.get(0).legs().get(0).destinationStopId()).isEqualTo(B);
        assertThat(paths.get(0).legs().get(1).originStopId()).isEqualTo(B);
    }

    @Test
    void rejectsTransferWhenConnectionIsTooShort() {
        RouteLine first = line("R1", 0, 30, A, B);
        RouteLine second = line("R2", 35, 60, B, C, D);
        JourneyGraph graph = new JourneyGraph(List.of(first, second), 45, 120);

        assertThat(graph.plan(A, D, 1)).isEmpty();
    }

    @Test
    void rejectsTransferWhenWaitIsTooLong() {
        RouteLine first = line("R1", 0, 30, A, B);
        RouteLine second = line("R2", 120, 60, B, C, D);
        JourneyGraph graph = new JourneyGraph(List.of(first, second), 5, 10);

        assertThat(graph.plan(A, D, 1)).isEmpty();
    }

    @Test
    void returnsEmptyWhenDestinationIsNotReachable() {
        JourneyGraph graph = new JourneyGraph(List.of(line("R1", 0, 60, A, B)), 5, 120);

        assertThat(graph.plan(A, D, 1)).isEmpty();
    }

    @Test
    void ordersJourneysByArrivalTime() {
        RouteLine slow = line("SLOW", 0, 120, A, D);
        RouteLine fast = line("FAST", 0, 60, A, D);
        JourneyGraph graph = new JourneyGraph(List.of(slow, fast), 5, 120);

        List<JourneyPath> paths = graph.plan(A, D, 1);

        assertThat(paths).hasSize(2);
        assertThat(paths.get(0).legs().get(0).routeCode()).isEqualTo("FAST");
        assertThat(paths.get(1).legs().get(0).routeCode()).isEqualTo("SLOW");
    }

    private RouteLine line(String code, int departureOffsetMinutes, int travelMinutes, UUID... stops) {
        List<StopCall> calls = new ArrayList<>();
        Instant departure = START.plusSeconds(departureOffsetMinutes * 60L);
        long stepSeconds = stops.length == 1 ? 0 : (travelMinutes * 60L) / (stops.length - 1);
        for (int index = 0; index < stops.length; index++) {
            Instant time = departure.plusSeconds(stepSeconds * index);
            calls.add(new StopCall(
                    stops[index],
                    code + "-" + index,
                    code + " Stop " + index,
                    index,
                    BigDecimal.valueOf(index),
                    time,
                    time));
        }
        return new RouteLine(
                UUID.randomUUID(),
                UUID.randomUUID(),
                code,
                code + " route",
                "Operator",
                "BUS-" + code,
                BigDecimal.valueOf(10),
                "INR",
                20,
                List.copyOf(calls));
    }
}
