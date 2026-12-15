package com.smartbus.server.fleet.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record DriverUpdateRequest(
        @NotBlank @Email @Size(max = 320) String email,
        @Size(min = 10, max = 100) String password,
        @NotBlank @Size(max = 150) String fullName,
        @Size(max = 20) String phone,
        @NotBlank @Size(max = 80) String licenseNumber,
        @NotNull LocalDate dateOfBirth,
        LocalDate joiningDate,
        @Pattern(regexp = "ACTIVE|SUSPENDED|INACTIVE") String status) {
}
