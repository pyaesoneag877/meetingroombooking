package com.example.meetingroombooking.booking.service;

import com.example.meetingroombooking.booking.entity.Frequency;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Turns a recurrence rule into the list of dates. The caller validates the input (interval >= 1, bounded range). */
public final class RecurrenceExpander {

    public static final int MAX_OCCURRENCES = 52;
    public static final int MAX_SPAN_DAYS = 366;

    private RecurrenceExpander() {
    }

    public static List<LocalDate> expand(Frequency frequency, int interval, Set<DayOfWeek> days,
                                         LocalDate start, LocalDate end) {
        List<LocalDate> dates = new ArrayList<>();
        switch (frequency) {
            case DAILY -> {
                for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(interval)) {
                    dates.add(day);
                }
            }
            case WEEKLY -> {
                // weeks are counted from the Monday of the week the series starts in
                LocalDate anchor = start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
                    if (!days.contains(day.getDayOfWeek())) {
                        continue;
                    }
                    LocalDate weekStart = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                    if (ChronoUnit.WEEKS.between(anchor, weekStart) % interval == 0) {
                        dates.add(day);
                    }
                }
            }
            case MONTHLY -> {
                // always counted from the start date, so a 31st becomes the 28th/30th only in short months
                for (int step = 0; ; step++) {
                    LocalDate day = start.plusMonths((long) step * interval);
                    if (day.isAfter(end)) {
                        break;
                    }
                    dates.add(day);
                }
            }
        }
        return dates;
    }
}