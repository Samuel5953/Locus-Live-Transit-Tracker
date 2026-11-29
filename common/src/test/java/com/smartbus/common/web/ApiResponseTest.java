package com.smartbus.common.web;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ApiResponseTest {

    @Test
    void buildsSuccessAndFailureResponses() {
        ApiResponse<String> success = ApiResponse.ok("done");
        ApiResponse<Void> failure = ApiResponse.failure("bad request");

        assertThat(success.success()).isTrue();
        assertThat(success.data()).isEqualTo("done");
        assertThat(success.timestamp()).isNotNull();
        assertThat(failure.success()).isFalse();
        assertThat(failure.message()).isEqualTo("bad request");
    }

    @Test
    void calculatesTotalPages() {
        PagedResponse<String> page = PagedResponse.of(java.util.List.of("a", "b"), 0, 2, 5);

        assertThat(page.totalPages()).isEqualTo(3);
        assertThat(page.content()).hasSize(2);
    }
}
