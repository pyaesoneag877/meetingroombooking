package com.example.meetingroombooking.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The full new state of the booking (a PUT replaces everything the form can edit). */
public record UpdateBookingRequest(
        @NotNull(message = "roomId is required")
        UUID roomId,

        @NotBlank(message = "title is required")
        @Size(max = 200, message = "title must be at most 200 characters")
        String title,

        @Size(max = 2000, message = "purpose must be at most 2000 characters")
        String purpose,

        @NotNull(message = "startTime is required")
        Instant startTime,

        @NotNull(message = "endTime is required")
        Instant endTime,

        @NotNull(message = "attendeeCount is required")
        @Min(value = 1, message = "attendeeCount must be at least 1")
        Integer attendeeCount,

        // null: keep the current selection (same room) or drop it (another room); a list replaces it
        @Size(max = 20, message = "at most 20 equipment items can be selected")
        List<@NotNull(message = "equipment must not contain null") @Valid EquipmentSelection> equipment) {
}