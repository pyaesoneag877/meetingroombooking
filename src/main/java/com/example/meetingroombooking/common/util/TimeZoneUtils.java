package com.example.meetingroombooking.common.util;

import com.example.meetingroombooking.common.exception.BadRequestException;

import java.time.ZoneId;

public final class TimeZoneUtils {

    private TimeZoneUtils() {
    }

    public static String normalize(String requested) {
        if (requested == null || requested.isBlank()) {
            return "UTC";
        }
        String zone = requested.trim();
        if (!ZoneId.getAvailableZoneIds().contains(zone)) {
            throw new BadRequestException("Invalid time zone: " + zone);
        }
        return zone;
    }
}