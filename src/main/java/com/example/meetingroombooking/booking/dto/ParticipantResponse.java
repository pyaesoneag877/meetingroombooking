package com.example.meetingroombooking.booking.dto;

import com.example.meetingroombooking.booking.entity.BookingParticipant;
import com.example.meetingroombooking.booking.entity.ResponseStatus;

import java.time.Instant;
import java.util.UUID;

public record ParticipantResponse(
        UUID id,
        UUID bookingId,
        boolean guest,
        UUID userId,
        String name,
        String email,
        ResponseStatus responseStatus,
        Instant createdAt) {

    /** @param showGuestEmail guests' email addresses are only shown to the organizer and admins */
    public static ParticipantResponse from(BookingParticipant participant, boolean showGuestEmail) {
        boolean guest = participant.getUser() == null;
        return new ParticipantResponse(
                participant.getId(),
                participant.getBooking().getId(),
                guest,
                guest ? null : participant.getUser().getId(),
                guest ? participant.getGuestName() : participant.getUser().getName(),
                guest ? (showGuestEmail ? participant.getGuestEmail() : null) : participant.getUser().getEmail(),
                participant.getResponseStatus(),
                participant.getCreatedAt());
    }
}