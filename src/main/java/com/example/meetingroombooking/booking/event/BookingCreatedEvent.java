package com.example.meetingroombooking.booking.event;

import java.util.UUID;

public record BookingCreatedEvent(UUID bookingId, UUID actorId) {
}