package com.smartbus.server.analytics.domain;

import java.time.Instant;

public record GpsFix(Instant recordedAt, double latitude, double longitude, double speedKmh) {
}
