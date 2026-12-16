package com.example.meetingroombooking.booking.event;

import java.util.List;
import java.util.UUID;

public record ParticipantsInvitedEvent(
        UUID bookingId, UUID actorId, List<UUID> userIds, List<GuestContact> guests) {

    public record GuestContact(String name, String email) {
    }
}