package com.smartbus.server.identity.api.dto;

import jakarta.validation.constraints.NotBlank;

public record VerifyPasswordRequest(@NotBlank String currentPassword) {
}
