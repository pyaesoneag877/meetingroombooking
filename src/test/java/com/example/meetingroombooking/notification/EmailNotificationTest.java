package com.example.meetingroombooking.notification;

import com.example.meetingroombooking.common.job.HousekeepingService;
import com.example.meetingroombooking.notification.email.EmailDispatchService;
import com.example.meetingroombooking.notification.email.EmailMessage;
import com.example.meetingroombooking.support.AbstractApiTest;
import com.example.meetingroombooking.support.FakeEmailSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EmailNotificationTest extends AbstractApiTest {

    @Autowired
    private EmailDispatchService dispatcher;
    @Autowired
    private FakeEmailSender fakeEmail;
    @Autowired
    private HousekeepingService housekeeping;

    // the dispatcher works on the whole outbox, so what earlier tests left in it must be cleared first
    @BeforeEach
    void emptyTheOutbox() {
        fakeEmail.reset();
        jdbc.update("delete from notifications where channel = 'EMAIL'");
    }

    @Test
    void aPendingBooking_queuesAnEmailForTheAdmins_thatTheDispatcherSends() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, at(9), at(10), 2);

        // nothing leaves the server during the request: the email waits in the outbox
        assertEquals(0, fakeEmail.all().size());
        assertEquals(1, emails(owner.email(), "PENDING"));
        assertEquals(0, emails(staff.email(), "PENDING"));
        // and the bell is not affected by it
        mockMvc.perform(get("/api/v1/notifications")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(jsonPath("$.data.totalElements").value(1));

        assertEquals(1, dispatcher.dispatchPending(50));

        List<EmailMessage> mails = fakeEmail.sentTo(owner.email());
        assertEquals(1, mails.size());
        EmailMessage mail = mails.get(0);
        assertEquals("Booking awaiting approval", mail.subject());
        assertTrue(mail.text().contains("Hello Owner,"));
        assertTrue(mail.text().contains("Room A"));
        assertTrue(mail.text().contains("Team sync"));
        assertTrue(mail.text().contains("http://localhost:5173/bookings/" + bookingId));
        assertTrue(mail.html().contains("View the booking"));
        assertEquals(1, emails(owner.email(), "SENT"));
        assertNotNull(jdbc.queryForObject(
                "select sent_at from notifications where channel = 'EMAIL' and recipient_email = ?",
                java.sql.Timestamp.class, owner.email()));

        // nothing is left to send
        assertEquals(0, dispatcher.dispatchPending(50));
        assertEquals(1, fakeEmail.sentTo(owner.email()).size());
    }

    @Test
    void aGuest_isEmailedAboutTheInvitationAndLaterChanges() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(organizer, roomId, at(9), at(10), 2);

        mockMvc.perform(post("/api/v1/bookings/" + bookingId + "/participants")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"guests\":[{\"name\":\"Visitor\",\"email\":\"Visitor@Client.com\"}]}"))
                .andExpect(status().isCreated());
        // a guest has no account: the row has an address and a name, but no user
        assertEquals(1, jdbc.queryForObject("select count(*) from notifications where channel = 'EMAIL' "
                + "and user_id is null and recipient_email = 'visitor@client.com' "
                + "and recipient_name = 'Visitor'", Integer.class));
        dispatcher.dispatchPending(50);

        mockMvc.perform(put("/api/v1/bookings/" + bookingId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roomId\":\"" + roomId + "\",\"title\":\"Team sync\",\"startTime\":\""
                                + at(11) + "\",\"endTime\":\"" + at(12) + "\",\"attendeeCount\":2}"))
                .andExpect(status().isOk());
        dispatcher.dispatchPending(50);

        cancelBooking(organizer, bookingId, "Plans changed").andExpect(status().isOk());
        dispatcher.dispatchPending(50);

        List<EmailMessage> mails = fakeEmail.sentTo("visitor@client.com");
        assertEquals(List.of("You were invited to a booking", "Booking updated", "Booking cancelled"),
                mails.stream().map(EmailMessage::subject).toList());
        assertTrue(mails.get(0).text().startsWith("Hello Visitor,"));
        assertTrue(mails.get(0).text().contains("invited you to"));
        assertFalse(mails.get(0).text().contains("/bookings/"));
        assertTrue(mails.get(2).text().contains("Plans changed"));
    }

    @Test
    void aFailedSend_isRetriedAfterADelay_andSucceedsOnceTheServerIsBack() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        createBooking(staff, roomId, at(9), at(10), 2);

        fakeEmail.setFailing(true);
        assertEquals(0, dispatcher.dispatchPending(50));
        assertEquals(1, emails(owner.email(), "FAILED"));
        assertEquals(1, attempts(owner.email()));
        assertTrue(lastError(owner.email()).contains("simulated SMTP outage"));

        // too soon: it is not tried again yet
        assertEquals(0, dispatcher.dispatchPending(50));
        assertEquals(1, attempts(owner.email()));

        age(owner.email());
        assertEquals(0, dispatcher.dispatchPending(50));
        assertEquals(2, attempts(owner.email()));

        fakeEmail.setFailing(false);
        age(owner.email());
        assertEquals(1, dispatcher.dispatchPending(50));
        assertEquals(1, emails(owner.email(), "SENT"));
        assertEquals(1, fakeEmail.sentTo(owner.email()).size());
        assertEquals(null, lastError(owner.email()));
    }

    @Test
    void anEmailThatKeepsFailing_isGivenUpOn() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        createBooking(staff, roomId, at(9), at(10), 2);
        jdbc.update("update notifications set notification_status = 'FAILED', attempts = 5, "
                        + "updated_at = now() - interval '1 hour' where channel = 'EMAIL' and recipient_email = ?",
                owner.email());

        assertEquals(0, dispatcher.dispatchPending(50));

        assertEquals(1, emails(owner.email(), "FAILED"));
        assertEquals(0, fakeEmail.all().size());
    }

    @Test
    void aBookingThatFails_queuesNoEmail() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        // a booking by an admin is confirmed on the spot, so nobody has to be emailed
        createBooking(owner, roomId, at(9), at(10), 2);
        assertEquals(0, jdbc.queryForObject("select count(*) from notifications where channel = 'EMAIL'", Integer.class));

        // the slot is taken, so this request is rolled back together with its notifications
        postBooking(staff, roomId, at(9), at(10), 2).andExpect(status().isConflict());

        assertEquals(0, jdbc.queryForObject("select count(*) from notifications where channel = 'EMAIL'", Integer.class));
    }

    @Test
    void oldDeliveredEmails_areRemoved_whileUnsentOnesStay() throws Exception {
        TestSession owner = registerOrganization();
        insertEmail(owner, "old sent", "SENT", 40);
        insertEmail(owner, "recent sent", "SENT", 5);
        insertEmail(owner, "old failed", "FAILED", 100);
        insertEmail(owner, "recent failed", "FAILED", 5);
        insertEmail(owner, "old pending", "PENDING", 100);

        assertTrue(housekeeping.purgeReadNotifications() >= 2);

        List<String> remaining = jdbc.queryForList(
                "select title from notifications where channel = 'EMAIL' order by title", String.class);
        assertEquals(List.of("old pending", "recent failed", "recent sent"), remaining);
    }

    @Test
    void twoDispatchersAtTheSameTime_sendEveryEmailExactlyOnce() throws Exception {
        TestSession owner = registerOrganization();
        for (int i = 0; i < 10; i++) {
            insertEmail(owner, "mail " + i, "PENDING", 0);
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
                return dispatcher.dispatchPending(50);
            }));
        }
        ready.await();
        go.countDown();

        int sent = 0;
        for (Future<Integer> result : results) {
            sent += result.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(10, sent);
        assertEquals(10, fakeEmail.sentTo(owner.email()).size());
        assertEquals(10, emails(owner.email(), "SENT"));
    }

    // ---------- helpers ----------

    // 2030-06-03 is a Monday
    private static String at(int hour) {
        return "2030-06-03T%02d:00:00Z".formatted(hour);
    }

    private int emails(String address, String status) {
        Integer count = jdbc.queryForObject("select count(*) from notifications where channel = 'EMAIL' "
                + "and recipient_email = ? and notification_status = ?", Integer.class, address, status);
        return count == null ? 0 : count;
    }

    private int attempts(String address) {
        Integer attempts = jdbc.queryForObject(
                "select attempts from notifications where channel = 'EMAIL' and recipient_email = ?",
                Integer.class, address);
        return attempts == null ? 0 : attempts;
    }

    private String lastError(String address) {
        return jdbc.queryForObject(
                "select last_error from notifications where channel = 'EMAIL' and recipient_email = ?",
                String.class, address);
    }

    // pretends the last attempt was a while ago
    private void age(String address) {
        jdbc.update("update notifications set updated_at = now() - interval '3 minutes' "
                + "where channel = 'EMAIL' and recipient_email = ?", address);
    }

    private void insertEmail(TestSession user, String title, String status, int ageInDays) {
        jdbc.update("insert into notifications (user_id, recipient_email, recipient_name, notification_type, "
                        + "channel, title, message, notification_status, created_at, updated_at) "
                        + "values (?, ?, 'Owner', 'BOOKING_CREATED', 'EMAIL', ?, 'x', ?, "
                        + "now() - (? * interval '1 day'), now() - (? * interval '1 day'))",
                UUID.fromString(user.userId()), user.email(), title, status, ageInDays, ageInDays);
    }
}