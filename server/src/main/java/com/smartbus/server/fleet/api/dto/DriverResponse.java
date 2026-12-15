package com.smartbus.server.fleet.api.dto;

import java.time.LocalDate;
import java.util.UUID;

public record DriverResponse(
        UUID id,
        UUID userId,
        String email,
        String fullName,
        String phone,
        String licenseNumber,
        LocalDate dateOfBirth,
        LocalDate joiningDate,
        String status) {
}
