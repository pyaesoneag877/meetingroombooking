package com.example.meetingroombooking.booking.dto;

public enum OccurrenceStatus {
    /** The room is free and the branch is open. */
    AVAILABLE,
    /** Another booking already holds the room. */
    CONFLICT,
    /** Outside the working hours of the branch. */
    CLOSED,
    /** The occurrence starts in the past. */
    PAST
}