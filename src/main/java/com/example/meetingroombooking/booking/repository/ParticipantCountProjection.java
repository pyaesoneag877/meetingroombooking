package com.example.meetingroombooking.booking.repository;

import java.util.UUID;

public interface ParticipantCountProjection {

    UUID getBookingId();

    Long getTotal();
}