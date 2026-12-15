package com.smartbus.server.tracking.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record DriverGrievanceStatusRequest(
        @NotBlank @Pattern(regexp = "IN_REVIEW|RESOLVED") String status,
        @Size(max = 500) String note) {
}
