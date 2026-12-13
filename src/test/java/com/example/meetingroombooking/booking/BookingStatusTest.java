package com.example.meetingroombooking.booking;

import com.example.meetingroombooking.booking.entity.BookingStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookingStatusTest {

    @Test
    void allowedTransitions() {
        assertTrue(BookingStatus.PENDING.canTransitionTo(BookingStatus.CONFIRMED));
        assertTrue(BookingStatus.PENDING.canTransitionTo(BookingStatus.CANCELLED));
        assertTrue(BookingStatus.CONFIRMED.canTransitionTo(BookingStatus.CANCELLED));
        assertTrue(BookingStatus.CONFIRMED.canTransitionTo(BookingStatus.COMPLETED));
        assertTrue(BookingStatus.CONFIRMED.canTransitionTo(BookingStatus.NO_SHOW));
    }

    @Test
    void forbiddenTransitions_andTerminalStatuses() {
        assertFalse(BookingStatus.PENDING.canTransitionTo(BookingStatus.COMPLETED));
        assertFalse(BookingStatus.PENDING.canTransitionTo(BookingStatus.NO_SHOW));
        assertFalse(BookingStatus.CONFIRMED.canTransitionTo(BookingStatus.PENDING));

        for (BookingStatus terminal : new BookingStatus[]{
                BookingStatus.CANCELLED, BookingStatus.COMPLETED, BookingStatus.NO_SHOW}) {
            for (BookingStatus target : BookingStatus.values()) {
                assertFalse(terminal.canTransitionTo(target), terminal + " must be final");
            }
        }
        assertEquals(5, BookingStatus.values().length);
    }
}