package com.example.meetingroombooking.common.exception;

import org.springframework.http.HttpStatus;

public class InvalidBookingStateException extends BusinessException {

    public InvalidBookingStateException(String message) {
        super(HttpStatus.CONFLICT, "INVALID_BOOKING_STATE", message);
    }
}