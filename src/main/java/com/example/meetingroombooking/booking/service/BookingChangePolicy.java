package com.example.meetingroombooking.booking.service;

import com.example.meetingroombooking.booking.config.BookingProperties;
import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.common.exception.BookingCutoffException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/** The rule shared by cancelling and rescheduling: ordinary users must act before the cutoff. */
@Component
@RequiredArgsConstructor
public class BookingChangePolicy {

    private final BookingProperties properties;

    /** @param action the past participle used in the message, e.g. "cancelled" or "rescheduled" */
    public void requireBeforeCutoff(Booking booking, String action) {
        Duration cutoff = Duration.ofMinutes(properties.changeCutoffMinutes());
        if (!Instant.now().isBefore(booking.getStartTime().minus(cutoff))) {
            throw new BookingCutoffException("A booking can only be " + action + " up to "
                    + properties.changeCutoffMinutes() + " minutes before it starts");
        }
    }
}