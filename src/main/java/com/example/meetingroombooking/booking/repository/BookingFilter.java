package com.example.meetingroombooking.booking.repository;

import com.example.meetingroombooking.booking.dto.BookingTiming;
import com.example.meetingroombooking.booking.entity.BookingStatus;

import java.time.Instant;
import java.util.Collection;
import java.util.UUID;

public record BookingFilter(
        UUID organizationId,
        UUID organizerId,
        UUID invitedUserId,
        Collection<BookingStatus> statuses,
        UUID roomId,
        UUID branchId,
        Instant startFrom,
        Instant startBefore,
        BookingTiming timing,
        Instant now,
        String search) {
}