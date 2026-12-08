package com.smartbus.server.feedback.api.dto;

import java.util.Map;

public record FeedbackSummaryResponse(
        double averageRating,
        long count,
        Map<Integer, Long> distribution) {
}
