package com.example.meetingroombooking.booking.dto;

import com.example.meetingroombooking.booking.entity.BookingSeries;
import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.entity.Frequency;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public record BookingSeriesResponse(
        UUID id,
        UUID roomId,
        String roomName,
        UUID userId,
        String userName,
        String title,
        String purpose,
        LocalTime startTime,
        LocalTime endTime,
        LocalDate startDate,
        LocalDate endDate,
        Frequency frequency,
        int intervalCount,
        List<DayOfWeek> daysOfWeek,
        int attendeeCount,
        String timeZone,
        BookingStatus status,
        Instant createdAt,
        List<BookingResponse> occurrences) {

    public static BookingSeriesResponse from(BookingSeries series, List<BookingResponse> occurrences) {
        List<DayOfWeek> days = series.getDaysOfWeek() == null || series.getDaysOfWeek().isBlank()
                ? List.of()
                : Arrays.stream(series.getDaysOfWeek().split(",")).map(DayOfWeek::valueOf).toList();
        return new BookingSeriesResponse(
                series.getId(),
                series.getMeetingRoom().getId(),
                series.getMeetingRoom().getRoomName(),
                series.getUser().getId(),
                series.getUser().getName(),
                series.getTitle(),
                series.getPurpose(),
                series.getStartTimeOfDay(),
                series.getEndTimeOfDay(),
                series.getSeriesStartDate(),
                series.getSeriesEndDate(),
                series.getFrequency(),
                series.getIntervalCount(),
                days,
                series.getAttendeeCount(),
                series.getTimeZone(),
                series.getBookingStatus(),
                series.getCreatedAt(),
                occurrences);
    }
}