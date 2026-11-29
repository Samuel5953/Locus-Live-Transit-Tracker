package com.smartbus.server.fleet.api.dto;

import java.util.UUID;

public record BusResponse(
        UUID id,
        String registrationNumber,
        String model,
        String busType,
        int capacity,
        boolean hasReservedSeats,
        String gpsDeviceId,
        boolean active) {
}
