package com.smartbus.server.booking.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record OfflineSyncRequest(
        @NotEmpty @Valid List<OfflineValidationRequest> validations) {
}
