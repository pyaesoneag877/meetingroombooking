package com.example.meetingroombooking.organization.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record WorkingHoursRequest(
        @NotNull(message = "days is required")
        @Size(min = 7, max = 7, message = "exactly 7 days (Monday to Sunday) are required")
        List<@NotNull(message = "a day entry must not be null") @Valid WorkingDayRequest> days) {
}