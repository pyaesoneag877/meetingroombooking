package com.example.meetingroombooking.booking.event;

import java.util.UUID;

public record SeriesChangedEvent(UUID seriesId, UUID actorId, Kind kind, int occurrences, String reason) {

    public enum Kind {
        CREATED,
        CONFIRMED,
        CANCELLED
    }
}