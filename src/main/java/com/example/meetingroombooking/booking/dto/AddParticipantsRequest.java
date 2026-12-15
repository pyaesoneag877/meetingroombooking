package com.example.meetingroombooking.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record AddParticipantsRequest(
        @Size(max = 20, message = "at most 20 users can be invited at once")
        List<@NotNull(message = "userIds must not contain null") UUID> userIds,

        @Size(max = 20, message = "at most 20 guests can be invited at once")
        List<@NotNull(message = "guests must not contain null") @Valid GuestInvite> guests) {
}