package com.example.meetingroombooking.booking.repository;

import com.example.meetingroombooking.booking.entity.ResponseStatus;

import java.util.UUID;

public interface MyAnswerProjection {

    UUID getBookingId();

    ResponseStatus getAnswer();
}