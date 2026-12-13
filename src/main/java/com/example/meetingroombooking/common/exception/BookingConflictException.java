package com.example.meetingroombooking.common.exception;

import org.springframework.http.HttpStatus;

public class BookingConflictException extends BusinessException {

    public BookingConflictException() {
        super(HttpStatus.CONFLICT, "BOOKING_CONFLICT", "The room is already booked for the selected time");
    }
}