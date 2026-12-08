package com.smartbus.server.planner.domain;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

public record JourneyPath(List<JourneyLeg> legs) {

    public int transfers() {
        return Math.max(0, legs.size() - 1);
    }

    public Instant departureAt() {
        return legs.get(0).departureAt();
    }

    public Instant arrivalAt() {
        return legs.get(legs.size() - 1).arrivalAt();
    }

    public long durationSeconds() {
        return Duration.between(departureAt(), arrivalAt()).getSeconds();
    }

    public BigDecimal totalFare() {
        BigDecimal total = BigDecimal.ZERO;
        for (JourneyLeg leg : legs) {
            if (leg.fareAmount() == null) {
                return null;
            }
            total = total.add(leg.fareAmount());
        }
        return total;
    }

    public String currency() {
        return legs.stream()
                .map(JourneyLeg::currency)
                .filter(currency -> currency != null)
                .findFirst()
                .orElse(null);
    }
}
