package com.example.meetingroombooking.booking.dto;

import java.time.Instant;
import java.time.LocalDate;

public record OccurrencePlan(LocalDate date, Instant startTime, Instant endTime, OccurrenceStatus status) {
}