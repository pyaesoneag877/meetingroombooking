package com.example.meetingroombooking.booking.event;

import java.util.UUID;

public record BookingRescheduledEvent(UUID bookingId, UUID actorId, boolean approvalReset) {
}