package com.example.meetingroombooking.booking.dto;

import com.example.meetingroombooking.booking.entity.ResponseStatus;
import jakarta.validation.constraints.NotNull;

public record RespondRequest(@NotNull(message = "response is required") ResponseStatus response) {
}