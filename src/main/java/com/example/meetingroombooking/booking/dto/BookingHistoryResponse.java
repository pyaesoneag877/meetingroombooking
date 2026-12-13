package com.example.meetingroombooking.booking.dto;

import com.example.meetingroombooking.booking.entity.BookingStatus;

import java.time.Instant;
import java.util.UUID;

public record BookingHistoryResponse(
        BookingStatus fromStatus,
        BookingStatus toStatus,
        UUID changedById,
        String changedByName,
        String reason,
        Instant createdAt) {
}