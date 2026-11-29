package com.smartbus.server.tracking.api.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;

public record LocationRequest(
        @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude,
        @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude,
        @DecimalMin("0.0") @DecimalMax("300.0") BigDecimal speedKmh,
        @DecimalMin("0.0") @DecimalMax("360.0") BigDecimal headingDeg,
        @DecimalMin("0.0") @DecimalMax("10000.0") BigDecimal accuracyM,
        Instant recordedAt) {
}
