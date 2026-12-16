package com.example.meetingroombooking.common.exception;

import org.springframework.http.HttpStatus;

public class SeriesConflictException extends BusinessException {

    public SeriesConflictException(String message) {
        super(HttpStatus.CONFLICT, "SERIES_CONFLICT", message);
    }
}