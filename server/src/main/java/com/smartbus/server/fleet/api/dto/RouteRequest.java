package com.smartbus.server.fleet.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record RouteRequest(
        @NotBlank @Size(max = 40) String code,
        @NotBlank @Size(max = 200) String name,
        @DecimalMin("0.0") BigDecimal distanceKm,
        Boolean active,
        @Valid @NotEmpty @Size(min = 2) List<RouteStopRequest> stops) {
}
