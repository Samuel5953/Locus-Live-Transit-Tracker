package com.smartbus.server.fleet.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record BusRequest(
        @NotBlank @Size(max = 40) String registrationNumber,
        @Size(max = 120) String model,
        @NotBlank @Pattern(regexp = "AC_SEATER|NON_AC_SEATER|AC_SLEEPER|NON_AC_SLEEPER") String busType,
        @Min(1) @Max(100) int capacity,
        boolean hasReservedSeats,
        @Size(max = 80) String gpsDeviceId,
        Boolean active) {
}
