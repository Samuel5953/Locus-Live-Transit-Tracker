package com.smartbus.server.fleet.api.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record RouteStopRequest(
        @NotNull UUID stopId,
        @DecimalMin("0.0") BigDecimal distanceFromOriginKm,
        @Min(0) Integer dwellSeconds) {
}
