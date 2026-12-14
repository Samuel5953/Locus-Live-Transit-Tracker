package com.smartbus.server.identity.api.dto;

import java.util.UUID;

public record AdminBusSummaryResponse(
        UUID id,
        UUID operatorId,
        String companyName,
        String registrationNumber,
        String model,
        String busType,
        int capacity,
        boolean hasReservedSeats,
        boolean active) {
}
