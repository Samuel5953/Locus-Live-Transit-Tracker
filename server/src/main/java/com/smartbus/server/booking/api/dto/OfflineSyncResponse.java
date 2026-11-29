package com.smartbus.server.booking.api.dto;

import java.util.List;

public record OfflineSyncResponse(
        int accepted,
        int rejected,
        List<VerifyTicketResponse> results) {
}
