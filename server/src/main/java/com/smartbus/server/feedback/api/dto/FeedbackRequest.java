package com.smartbus.server.feedback.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record FeedbackRequest(
        UUID tripId,
        UUID busId,
        @Min(1) @Max(5) int rating,
        @Size(max = 2000) String comment) {
}
