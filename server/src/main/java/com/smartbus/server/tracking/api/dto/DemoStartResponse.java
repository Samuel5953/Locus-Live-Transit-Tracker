package com.smartbus.server.tracking.api.dto;

import java.util.List;
import java.util.UUID;

public record DemoStartResponse(
        String operatorEmail,
        String driverEmail,
        String password,
        List<UUID> tripIds,
        int liveTrips,
        int staleTrips) {
}
