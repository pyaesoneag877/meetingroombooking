package com.example.meetingroombooking.booking.event;

import com.example.meetingroombooking.booking.entity.ResponseStatus;

import java.util.UUID;

public record ParticipantRespondedEvent(UUID bookingId, String responderName, ResponseStatus response) {
}