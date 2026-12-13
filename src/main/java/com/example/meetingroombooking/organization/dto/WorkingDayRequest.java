package com.example.meetingroombooking.organization.dto;

import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.time.LocalTime;

public record WorkingDayRequest(
        @NotNull(message = "dayOfWeek is required") DayOfWeek dayOfWeek,
        boolean closed,
        LocalTime openTime,
        LocalTime closeTime) {
}