package com.example.meetingroombooking.booking.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GuestInvite(
        @NotBlank(message = "name is required")
        @Size(max = 150, message = "name must be at most 150 characters")
        String name,

        @NotBlank(message = "email is required")
        @Email(message = "email is invalid")
        @Size(max = 255, message = "email must be at most 255 characters")
        String email) {
}