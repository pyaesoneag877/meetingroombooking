package com.example.meetingroombooking.booking.entity;

import java.util.List;

public enum BookingStatus {
    PENDING,
    CONFIRMED,
    CANCELLED,
    COMPLETED,
    NO_SHOW;

    /** The statuses that keep a room (and its equipment) occupied. */
    public static final List<BookingStatus> OCCUPYING = List.of(PENDING, CONFIRMED);

    /** The statuses of a booking that actually took place. */
    public static final List<BookingStatus> HAPPENED = List.of(COMPLETED, NO_SHOW);

    public boolean canTransitionTo(BookingStatus target) {
        return switch (this) {
            case PENDING -> target == CONFIRMED || target == CANCELLED;
            case CONFIRMED -> target == CANCELLED || target == COMPLETED || target == NO_SHOW;
            case CANCELLED, COMPLETED, NO_SHOW -> false;
        };
    }
}