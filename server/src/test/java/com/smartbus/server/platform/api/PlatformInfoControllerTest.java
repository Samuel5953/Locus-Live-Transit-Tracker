package com.smartbus.server.platform.api;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PlatformInfoControllerTest {

    @Test
    void exposesPhaseOneMetadata() {
        PlatformInfoController controller = new PlatformInfoController("Smart Bus", "0.1.0", "test");

        var response = controller.info();

        assertThat(response.success()).isTrue();
        assertThat(response.data().name()).isEqualTo("Smart Bus");
        assertThat(response.data().modules()).contains("tracking", "booking");
    }
}
