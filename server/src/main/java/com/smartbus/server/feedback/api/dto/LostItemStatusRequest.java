package com.smartbus.server.feedback.api.dto;

import jakarta.validation.constraints.NotBlank;

public record LostItemStatusRequest(@NotBlank String status) {
}
