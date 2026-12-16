package com.example.meetingroombooking.booking.event;

import com.example.meetingroombooking.booking.entity.BookingStatus;

import java.util.UUID;

/** @param actorId who changed the status; null when the system did (for example an expired booking) */
public record BookingStatusChangedEvent(
        UUID bookingId, UUID actorId, BookingStatus from, BookingStatus to, String reason) {
}