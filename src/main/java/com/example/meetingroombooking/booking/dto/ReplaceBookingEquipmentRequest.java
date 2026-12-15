package com.example.meetingroombooking.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** The complete selection; an empty list removes all equipment from the booking. */
public record ReplaceBookingEquipmentRequest(
        @NotNull(message = "equipment is required")
        @Size(max = 20, message = "at most 20 equipment items can be selected")
        List<@NotNull(message = "equipment must not contain null") @Valid EquipmentSelection> equipment) {
}