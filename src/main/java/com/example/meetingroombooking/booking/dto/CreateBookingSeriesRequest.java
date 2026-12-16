package com.example.meetingroombooking.booking.dto;

import com.example.meetingroombooking.booking.entity.Frequency;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record CreateBookingSeriesRequest(
        @NotNull(message = "roomId is required")
        UUID roomId,

        @NotBlank(message = "title is required")
        @Size(max = 200, message = "title must be at most 200 characters")
        String title,

        @Size(max = 2000, message = "purpose must be at most 2000 characters")
        String purpose,

        // local times in the organization's time zone, e.g. "09:00"
        @NotNull(message = "startTime is required")
        LocalTime startTime,

        @NotNull(message = "endTime is required")
        LocalTime endTime,

        @NotNull(message = "startDate is required")
        LocalDate startDate,

        @NotNull(message = "endDate is required")
        LocalDate endDate,

        @NotNull(message = "frequency is required")
        Frequency frequency,

        // every N days/weeks/months; defaults to 1
        @Min(value = 1, message = "intervalCount must be at least 1")
        @Max(value = 52, message = "intervalCount must be at most 52")
        Integer intervalCount,

        // required for WEEKLY, not allowed otherwise
        List<@NotNull(message = "daysOfWeek must not contain null") DayOfWeek> daysOfWeek,

        @NotNull(message = "attendeeCount is required")
        @Min(value = 1, message = "attendeeCount must be at least 1")
        Integer attendeeCount,

        // optional: the same equipment is reserved for every occurrence
        @Size(max = 20, message = "at most 20 equipment items can be selected")
        List<@NotNull(message = "equipment must not contain null") @Valid EquipmentSelection> equipment,

        // book the free occurrences and skip the others instead of failing
        Boolean skipConflicts,

        // only report what would happen, create nothing
        Boolean dryRun) {
}