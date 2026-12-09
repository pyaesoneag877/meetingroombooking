package com.example.meetingroombooking.common.dto;

import java.time.Instant;

public record ApiResult<T>(boolean success, String message, T data, Instant timestamp) {

    public static <T> ApiResult<T> ok(T data) {
        return new ApiResult<>(true, "OK", data, Instant.now());
    }

    public static <T> ApiResult<T> ok(String message, T data) {
        return new ApiResult<>(true, message, data, Instant.now());
    }

    public static ApiResult<Void> message(String message) {
        return new ApiResult<>(true, message, null, Instant.now());
    }
}