package com.smartbus.server.feedback.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record LostItemRequest(
        UUID tripId,
        UUID stopId,
        @NotBlank @Size(max = 150) String itemName,
        @Size(max = 2000) String description,
        @Size(max = 20) String contactPhone) {
}
