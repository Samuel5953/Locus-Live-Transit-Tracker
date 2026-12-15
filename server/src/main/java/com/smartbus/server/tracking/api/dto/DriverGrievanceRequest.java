package com.smartbus.server.tracking.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record DriverGrievanceRequest(
        @NotNull UUID tripId,
        @NotBlank @Pattern(regexp = "SCHEDULE_ISSUE|VEHICLE_CONDITION|ROUTE_HAZARD|PASSENGER_ISSUE|OTHER") String category,
        @NotBlank @Size(max = 150) String subject,
        @NotBlank @Size(max = 2000) String description) {
}
