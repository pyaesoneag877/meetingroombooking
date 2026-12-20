package com.example.meetingroombooking.notification;

import com.example.meetingroombooking.notification.service.ReminderService;
import com.example.meetingroombooking.support.AbstractApiTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReminderJobTest extends AbstractApiTest {

    @Autowired
    private ReminderService reminders;

    // the job looks at the whole database, so the bookings other tests left behind must not count
    @BeforeEach
    void ignoreWhatEarlierTestsLeftBehind() {
        jdbc.update("update booking set reminder_sent_at = now() where reminder_sent_at is null");
    }

    @Test
    void aConfirmedBookingStartingSoon_remindsTheOrganizerAndEveryoneWhoIsExpected() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        TestSession decliner = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = insertBooking(roomId, organizer.userId(),
                minutesFromNow(30), minutesFromNow(90), "CONFIRMED");
        addUser(bookingId, colleague.userId(), "NOT_RESPONDED");
        addUser(bookingId, decliner.userId(), "DECLINED");
        addGuest(bookingId, "Visitor", "visitor@client.com");

        assertEquals(1, reminders.sendDueReminders(100));

        notifications(organizer)
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].type").value("BOOKING_REMINDER"))
                .andExpect(jsonPath("$.data.content[0].title").value("Booking reminder"))
                .andExpect(jsonPath("$.data.content[0].bookingId").value(bookingId))
                .andExpect(jsonPath("$.data.content[0].message",
                        startsWith("Reminder: \"Seeded booking\" starts in ")))
                .andExpect(jsonPath("$.data.content[0].message", containsString(" minutes in Room A (")))
                .andExpect(jsonPath("$.data.content[0].message", containsString("(UTC)")));
        notifications(colleague).andExpect(jsonPath("$.data.totalElements").value(1));
        // somebody who said no is not reminded
        notifications(decliner).andExpect(jsonPath("$.data.totalElements").value(0));

        // the emails wait in the outbox: one per person, and an outside guest gets one too
        assertEquals(1, emailsOf(bookingId, organizer.email()));
        assertEquals(1, emailsOf(bookingId, colleague.email()));
        assertEquals(0, emailsOf(bookingId, decliner.email()));
        assertEquals(1, emailsOf(bookingId, "visitor@client.com"));
        assertTrue(reminded(bookingId));

        // a booking is reminded only once
        assertEquals(0, reminders.sendDueReminders(100));
        notifications(organizer).andExpect(jsonPath("$.data.totalElements").value(1));
        assertEquals(1, emailsOf(bookingId, organizer.email()));
    }

    @Test
    void otherBookings_areLeftAlone() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        String branchId = defaultBranchId(owner);
        insertBooking(createRoom(owner, branchId, "Later", 10), organizer.userId(),
                hoursFromNow(3), hoursFromNow(4), "CONFIRMED");
        insertBooking(createRoom(owner, branchId, "Running", 10), organizer.userId(),
                minutesFromNow(-10), minutesFromNow(50), "CONFIRMED");
        insertBooking(createRoom(owner, branchId, "Unapproved", 10), organizer.userId(),
                minutesFromNow(30), minutesFromNow(90), "PENDING");
        insertBooking(createRoom(owner, branchId, "Cancelled", 10), organizer.userId(),
                minutesFromNow(30), minutesFromNow(90), "CANCELLED");

        assertEquals(0, reminders.sendDueReminders(100));

        notifications(organizer).andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void movingABooking_makesANewReminderPossible() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = insertBooking(roomId, organizer.userId(),
                minutesFromNow(30), minutesFromNow(90), "CONFIRMED");

        assertEquals(1, reminders.sendDueReminders(100));
        assertTrue(reminded(bookingId));

        // an admin moves it to another day: the old reminder no longer applies
        mockMvc.perform(put("/api/v1/bookings/" + bookingId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roomId\":\"" + roomId + "\",\"title\":\"Seeded booking\","
                                + "\"startTime\":\"2030-06-03T09:00:00Z\",\"endTime\":\"2030-06-03T10:00:00Z\","
                                + "\"attendeeCount\":2}"))
                .andExpect(status().isOk());
        assertFalse(reminded(bookingId));
        assertEquals(0, reminders.sendDueReminders(100));

        // when the new time comes close, it is reminded again
        jdbc.update("update booking set start_time = now() + interval '30 minutes', "
                + "end_time = now() + interval '90 minutes' where id = ?", UUID.fromString(bookingId));
        assertEquals(1, reminders.sendDueReminders(100));
        assertEquals(2, reminderNotifications(organizer));
    }

    @Test
    void twoServersRunningTheJobAtTheSameTime_remindEveryBookingOnce() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        for (int i = 0; i < 6; i++) {
            insertBooking(roomId, organizer.userId(),
                    minutesFromNow(5 + i * 5L), minutesFromNow(8 + i * 5L), "CONFIRMED");
        }

        int threads = 2;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return reminders.sendDueReminders(100);
            }));
        }
        ready.await();
        go.countDown();

        int reminded = 0;
        for (Future<Integer> result : results) {
            reminded += result.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(6, reminded);
        assertEquals(6, reminderNotifications(organizer));
    }

    // ---------- helpers ----------

    private static Instant minutesFromNow(long minutes) {
        return Instant.now().plus(Duration.ofMinutes(minutes));
    }

    private ResultActions notifications(TestSession actor) throws Exception {
        return mockMvc.perform(get("/api/v1/notifications")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    private int reminderNotifications(TestSession actor) {
        Integer count = jdbc.queryForObject("select count(*) from notifications where user_id = ? "
                        + "and notification_type = 'BOOKING_REMINDER' and channel = 'IN_APP'",
                Integer.class, UUID.fromString(actor.userId()));
        return count == null ? 0 : count;
    }

    private int emailsOf(String bookingId, String address) {
        Integer count = jdbc.queryForObject("select count(*) from notifications where booking_id = ? "
                        + "and channel = 'EMAIL' and notification_type = 'BOOKING_REMINDER' and recipient_email = ?",
                Integer.class, UUID.fromString(bookingId), address);
        return count == null ? 0 : count;
    }

    private boolean reminded(String bookingId) {
        Boolean reminded = jdbc.queryForObject("select reminder_sent_at is not null from booking where id = ?",
                Boolean.class, UUID.fromString(bookingId));
        return Boolean.TRUE.equals(reminded);
    }

    private void addUser(String bookingId, String userId, String response) {
        jdbc.update("insert into booking_participants (booking_id, user_id, response_status) values (?, ?, ?)",
                UUID.fromString(bookingId), UUID.fromString(userId), response);
    }

    private void addGuest(String bookingId, String name, String email) {
        jdbc.update("insert into booking_participants (booking_id, guest_name, guest_email) values (?, ?, ?)",
                UUID.fromString(bookingId), name, email);
    }
}