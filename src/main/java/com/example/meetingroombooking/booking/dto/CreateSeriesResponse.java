package com.example.meetingroombooking.booking.dto;

import java.util.List;

/** @param series null for a dry run; {@code available}/{@code skipped} count the occurrences created/not created */
public record CreateSeriesResponse(
        boolean dryRun,
        BookingSeriesResponse series,
        List<OccurrencePlan> plan,
        int available,
        int skipped) {
}