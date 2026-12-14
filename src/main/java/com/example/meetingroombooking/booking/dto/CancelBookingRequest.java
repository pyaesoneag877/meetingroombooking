package com.example.meetingroombooking.booking.dto;

import jakarta.validation.constraints.Size;

public record CancelBookingRequest(
        @Size(max = 500, message = "reason must be at most 500 characters")
        String reason) {
}