package com.smartbus.common.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GeoPointTest {

    @Test
    void calculatesKnownDistance() {
        GeoPoint delhi = new GeoPoint(28.6139, 77.2090);
        GeoPoint jaipur = new GeoPoint(26.9124, 75.7873);

        assertThat(delhi.distanceKmTo(jaipur)).isBetween(230.0, 240.0);
        assertThat(delhi.distanceKmTo(delhi)).isZero();
    }

    @Test
    void rejectsInvalidCoordinates() {
        assertThatThrownBy(() -> new GeoPoint(91, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GeoPoint(0, 181)).isInstanceOf(IllegalArgumentException.class);
    }
}
