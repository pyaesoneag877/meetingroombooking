package com.example.meetingroombooking.booking.rsvp;

import com.example.meetingroombooking.booking.entity.ResponseStatus;
import jakarta.validation.constraints.NotNull;

public record RsvpRespondRequest(@NotNull(message = "response is required") ResponseStatus response) {
}