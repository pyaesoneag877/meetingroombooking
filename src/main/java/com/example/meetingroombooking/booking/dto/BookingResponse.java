package com.example.meetingroombooking.booking.dto;

import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.entity.ResponseStatus;

import java.time.Instant;
import java.util.List;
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
        Instant createdAt,
        long participantCount,
        ResponseStatus myResponse,
        List<BookingEquipmentResponse> equipment,
        boolean canCancel,
        boolean canReschedule,
        boolean canEdit,
        boolean canApprove,
        UUID seriesId,
        boolean seriesException) {
}