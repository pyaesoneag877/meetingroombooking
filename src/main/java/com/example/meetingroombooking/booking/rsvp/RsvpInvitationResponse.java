package com.example.meetingroombooking.booking.rsvp;

import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.entity.ResponseStatus;

import java.time.Instant;

/** What a guest may see through their link: nothing about the other participants and no internal ids. */
public record RsvpInvitationResponse(
        String title,
        String roomName,
        String branchName,
        String location,
        Instant startTime,
        Instant endTime,
        String timeZone,
        String organizerName,
        String guestName,
        ResponseStatus response,
        BookingStatus bookingStatus,
        boolean canRespond) {
}