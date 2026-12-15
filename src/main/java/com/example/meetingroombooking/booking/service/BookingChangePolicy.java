package com.example.meetingroombooking.booking.service;

import com.example.meetingroombooking.booking.config.BookingProperties;
import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.common.exception.BookingCutoffException;
import com.example.meetingroombooking.common.exception.InvalidBookingStateException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/** The rule shared by cancelling and rescheduling: ordinary users must act before the cutoff. */
@Component
@RequiredArgsConstructor
public class BookingChangePolicy {

    private final BookingProperties properties;

    public boolean isBeforeCutoff(Booking booking) {
        Duration cutoff = Duration.ofMinutes(properties.changeCutoffMinutes());
        return Instant.now().isBefore(booking.getStartTime().minus(cutoff));
    }

    /** @param action the past participle used in the message, e.g. "cancelled" or "rescheduled" */
    public void requireBeforeCutoff(Booking booking, String action) {
        if (!isBeforeCutoff(booking)) {
            throw new BookingCutoffException("A booking can only be " + action + " up to "
                    + properties.changeCutoffMinutes() + " minutes before it starts");
        }
    }

    /** Participants, equipment and similar details can only be edited while the booking is still open. */
    public void requireOpen(Booking booking, String subject) {
        BookingStatus status = booking.getBookingStatus();
        if (status != BookingStatus.PENDING && status != BookingStatus.CONFIRMED) {
            throw new InvalidBookingStateException(subject
                    + " can only be changed on pending or confirmed bookings (current status: " + status + ")");
        }
        if (!booking.getEndTime().isAfter(Instant.now())) {
            throw new InvalidBookingStateException("The booking has already ended");
        }
    }
}