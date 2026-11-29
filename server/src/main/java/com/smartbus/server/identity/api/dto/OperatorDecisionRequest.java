package com.smartbus.server.identity.api.dto;

import jakarta.validation.constraints.Size;

public record OperatorDecisionRequest(@Size(max = 500) String reason) {
}
