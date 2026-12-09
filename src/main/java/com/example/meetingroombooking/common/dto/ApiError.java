package com.example.meetingroombooking.common.dto;

import java.time.Instant;
import java.util.List;

public record ApiError(
        boolean success,
        Instant timestamp,
        int status,
        String code,
        String message,
        String path,
        List<FieldViolation> fieldErrors) {

    public record FieldViolation(String field, String message) {
    }

    public static ApiError of(int status, String code, String message, String path) {
        return new ApiError(false, Instant.now(), status, code, message, path, List.of());
    }

    public static ApiError of(int status, String code, String message, String path,
                              List<FieldViolation> fieldErrors) {
        return new ApiError(false, Instant.now(), status, code, message, path, fieldErrors);
    }
}