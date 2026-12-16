package com.example.meetingroombooking.booking;

import com.example.meetingroombooking.booking.entity.Frequency;
import com.example.meetingroombooking.booking.service.RecurrenceExpander;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RecurrenceExpanderTest {

    private static LocalDate d(int month, int day) {
        return LocalDate.of(2030, month, day);
    }

    @Test
    void daily_everyTwoDays() {
        assertEquals(List.of(d(6, 3), d(6, 5), d(6, 7), d(6, 9)),
                RecurrenceExpander.expand(Frequency.DAILY, 2, Set.of(), d(6, 3), d(6, 10)));
    }

    @Test
    void weekly_twoDaysEveryWeek() {
        // 2030-06-03 is a Monday
        assertEquals(List.of(d(6, 3), d(6, 5), d(6, 10), d(6, 12)),
                RecurrenceExpander.expand(Frequency.WEEKLY, 1,
                        Set.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), d(6, 3), d(6, 16)));
    }

    @Test
    void weekly_everyOtherWeek() {
        assertEquals(List.of(d(6, 3), d(6, 17), d(7, 1)),
                RecurrenceExpander.expand(Frequency.WEEKLY, 2, Set.of(DayOfWeek.MONDAY), d(6, 3), d(7, 1)));
    }

    @Test
    void weekly_startingMidWeek_skipsTheDaysBeforeTheStartDate() {
        // starts on Wednesday the 5th: the Monday of that week (the 3rd) is before the start
        assertEquals(List.of(d(6, 5), d(6, 10), d(6, 12)),
                RecurrenceExpander.expand(Frequency.WEEKLY, 1,
                        Set.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), d(6, 5), d(6, 12)));
    }

    @Test
    void weekly_everyOtherWeek_startingMidWeek() {
        assertEquals(List.of(d(6, 5), d(6, 17), d(6, 19)),
                RecurrenceExpander.expand(Frequency.WEEKLY, 2,
                        Set.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), d(6, 5), d(6, 30)));
    }

    @Test
    void monthly_onThe31st_usesTheLastDayOfShortMonths() {
        assertEquals(List.of(d(1, 31), d(2, 28), d(3, 31), d(4, 30)),
                RecurrenceExpander.expand(Frequency.MONTHLY, 1, Set.of(), d(1, 31), d(4, 30)));
    }

    @Test
    void monthly_everyThreeMonths() {
        assertEquals(List.of(d(1, 15), d(4, 15), d(7, 15), d(10, 15)),
                RecurrenceExpander.expand(Frequency.MONTHLY, 3, Set.of(), d(1, 15), d(12, 31)));
    }
}