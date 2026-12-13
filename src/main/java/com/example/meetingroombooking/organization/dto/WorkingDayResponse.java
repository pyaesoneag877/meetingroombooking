package com.example.meetingroombooking.organization.dto;

import java.time.DayOfWeek;
import java.time.LocalTime;

public record WorkingDayResponse(DayOfWeek dayOfWeek, boolean closed, LocalTime openTime, LocalTime closeTime) {
}