package com.homeschool.platform.common.api;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ApiResponseTest {

    @Test
    void successUsesZeroCodeAndTimestamp() {
        ApiResponse<String> response = ApiResponse.success("ok");

        assertThat(response.code()).isZero();
        assertThat(response.data()).isEqualTo("ok");
        assertThat(response.timestamp()).isPositive();
    }

    @Test
    void failureKeepsBusinessCodeAndTimestamp() {
        ApiResponse<Void> response =
                ApiResponse.failure(ApiErrorCodes.VALIDATION_FAILED, "invalid");

        assertThat(response.code()).isEqualTo(1001);
        assertThat(response.message()).isEqualTo("invalid");
        assertThat(response.timestamp()).isPositive();
    }
}
