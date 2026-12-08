package com.smartbus.server.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitFilterTest {

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void allowsRequestsUnderLimitAndBlocksTheNextOne() throws Exception {
        RateLimitFilter filter = filter(properties(true, 2, 2, 60));

        assertThat(call(filter, "/api/v1/passenger/stops", "10.0.0.1").getStatus()).isEqualTo(200);
        assertThat(call(filter, "/api/v1/passenger/stops", "10.0.0.1").getStatus()).isEqualTo(200);

        MockHttpServletResponse blocked = call(filter, "/api/v1/passenger/stops", "10.0.0.1");

        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(blocked.getHeader("Retry-After")).isNotNull();
        assertThat(blocked.getContentAsString()).contains("Too many requests");
    }

    @Test
    void tracksClientsSeparately() throws Exception {
        RateLimitFilter filter = filter(properties(true, 1, 1, 60));

        assertThat(call(filter, "/api/v1/passenger/stops", "10.0.0.1").getStatus()).isEqualTo(200);
        assertThat(call(filter, "/api/v1/passenger/stops", "10.0.0.2").getStatus()).isEqualTo(200);
        assertThat(call(filter, "/api/v1/passenger/stops", "10.0.0.1").getStatus()).isEqualTo(429);
    }

    @Test
    void appliesStricterLimitToAuthEndpoints() throws Exception {
        RateLimitFilter filter = filter(properties(true, 10, 1, 60));

        assertThat(call(filter, "/api/v1/auth/login", "10.0.0.1").getStatus()).isEqualTo(200);
        assertThat(call(filter, "/api/v1/auth/login", "10.0.0.1").getStatus()).isEqualTo(429);
        assertThat(call(filter, "/api/v1/passenger/stops", "10.0.0.1").getStatus()).isEqualTo(200);
    }

    @Test
    void skipsFilterWhenDisabled() throws Exception {
        RateLimitFilter filter = filter(properties(false, 1, 1, 60));

        for (int index = 0; index < 5; index++) {
            assertThat(call(filter, "/api/v1/passenger/stops", "10.0.0.1").getStatus()).isEqualTo(200);
        }
    }

    @Test
    void skipsNonApiAndWebhookRequests() throws Exception {
        RateLimitFilter filter = filter(properties(true, 1, 1, 60));

        assertThat(call(filter, "/actuator/health", "10.0.0.1").getStatus()).isEqualTo(200);
        assertThat(call(filter, "/actuator/health", "10.0.0.1").getStatus()).isEqualTo(200);
        assertThat(call(filter, "/api/v1/payments/webhook/sandbox", "10.0.0.1").getStatus()).isEqualTo(200);
        assertThat(call(filter, "/api/v1/payments/webhook/sandbox", "10.0.0.1").getStatus()).isEqualTo(200);
    }

    private MockHttpServletResponse call(RateLimitFilter filter, String path, String remoteAddr) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setRemoteAddr(remoteAddr);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    private RateLimitFilter filter(RateLimitProperties properties) {
        return new RateLimitFilter(properties, new ObjectMapper().findAndRegisterModules());
    }

    private RateLimitProperties properties(
            boolean enabled,
            int requestsPerWindow,
            int authRequestsPerWindow,
            long windowSeconds) {
        RateLimitProperties properties = new RateLimitProperties();
        properties.setEnabled(enabled);
        properties.setRequestsPerWindow(requestsPerWindow);
        properties.setAuthRequestsPerWindow(authRequestsPerWindow);
        properties.setWindowSeconds(windowSeconds);
        return properties;
    }
}
