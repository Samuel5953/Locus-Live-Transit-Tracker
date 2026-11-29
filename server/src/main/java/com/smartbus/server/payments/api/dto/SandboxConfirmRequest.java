package com.smartbus.server.payments.api.dto;

import jakarta.validation.constraints.NotBlank;

public record SandboxConfirmRequest(
        @NotBlank String outcome,
        String failureReason) {
}
