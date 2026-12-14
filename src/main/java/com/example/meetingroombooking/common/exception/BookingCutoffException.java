package com.example.meetingroombooking.common.exception;

import org.springframework.http.HttpStatus;

public class BookingCutoffException extends BusinessException {

  public BookingCutoffException(String message) {
    super(HttpStatus.CONFLICT, "BOOKING_CUTOFF_PASSED", message);
  }
}