package com.example.meetingroombooking.booking.dto;

import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.booking.entity.BookingStatus;

import java.time.Instant;
import java.util.UUID;

public record BookingResponse(
        UUID id,
        UUID roomId,
        String roomName,
        UUID branchId,
        String branchName,
        UUID userId,
        String userName,
        String title,
        String purpose,
        Instant startTime,
        Instant endTime,
        int attendeeCount,
        BookingStatus status,
        String cancellationReason,
        Instant createdAt) {

    public static BookingResponse from(Booking booking) {
        return new BookingResponse(
                booking.getId(),
                booking.getMeetingRoom().getId(),
                booking.getMeetingRoom().getRoomName(),
                booking.getMeetingRoom().getBranch().getId(),
                booking.getMeetingRoom().getBranch().getBranchName(),
                booking.getUser().getId(),
                booking.getUser().getName(),
                booking.getTitle(),
                booking.getPurpose(),
                booking.getStartTime(),
                booking.getEndTime(),
                booking.getAttendeeCount(),
                booking.getBookingStatus(),
                booking.getCancellationReason(),
                booking.getCreatedAt());
    }
}