package com.example.meetingroombooking.booking.dto;

public enum BookingScope {
    /** Bookings the caller organized. */
    MINE,
    /** Bookings the caller was invited to. */
    INVITED,
    /** Every booking of the organization (admins only). */
    ALL
}