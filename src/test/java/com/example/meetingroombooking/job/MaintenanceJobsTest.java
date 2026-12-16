package com.example.meetingroombooking.job;

import com.example.meetingroombooking.booking.service.BookingMaintenanceService;
import com.example.meetingroombooking.common.job.HousekeepingService;
import com.example.meetingroombooking.common.job.ScheduledJobs;
import com.example.meetingroombooking.common.storage.FileDeletionService;
import com.example.meetingroombooking.support.AbstractApiTest;
import com.example.meetingroombooking.support.FakeImageStorage;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MaintenanceJobsTest extends AbstractApiTest {

    private static final byte[] PNG_HEADER = {
            (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0
    };

    @Autowired
    private BookingMaintenanceService maintenance;
    @Autowired
    private HousekeepingService housekeeping;
    @Autowired
    private FileDeletionService fileDeletion;
    @Autowired
    private FakeImageStorage fakeStorage;
    @Autowired
    private ApplicationContext context;

    // the jobs look at the whole database, so what earlier tests left behind must not get in the way
    @BeforeEach
    void clearBacklog() {
        jdbc.update("update booking set booking_status = 'COMPLETED' "
                + "where booking_status in ('PENDING', 'CONFIRMED') and start_time <= now()");
        jdbc.update("delete from pending_file_deletions");
        fakeStorage.setFailDeletes(false);
    }

    @Test
    void theSchedulerIsSwitchedOffInTests() {
        assertEquals(0, context.getBeanNamesForType(ScheduledJobs.class).length);
    }

    @Test
    void finishedConfirmedBookings_areCompleted_andNothingElseIs() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String ended = insertBooking(roomId, owner.userId(), hoursFromNow(-10), hoursFromNow(-9), "CONFIRMED");
        String running = insertBooking(roomId, owner.userId(), hoursFromNow(-1), hoursFromNow(1), "CONFIRMED");
        String upcoming = insertBooking(roomId, owner.userId(), hoursFromNow(5), hoursFromNow(6), "CONFIRMED");
        String pendingEnded = insertBooking(roomId, owner.userId(), hoursFromNow(-8), hoursFromNow(-7), "PENDING");
        String cancelledEnded = insertBooking(roomId, owner.userId(), hoursFromNow(-6), hoursFromNow(-5), "CANCELLED");

        assertEquals(1, maintenance.completeFinishedBookings(100));

        statusOf(owner, ended, "COMPLETED");
        statusOf(owner, running, "CONFIRMED");
        statusOf(owner, upcoming, "CONFIRMED");
        statusOf(owner, pendingEnded, "PENDING");
        statusOf(owner, cancelledEnded, "CANCELLED");

        // the change is recorded as made by the system
        history(owner, ended)
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].fromStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.data[0].toStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.data[0].changedById").isEmpty())
                .andExpect(jsonPath("$.data[0].reason").value("Completed automatically"));

        // running it again finds nothing more to do
        assertEquals(0, maintenance.completeFinishedBookings(100));
    }

    @Test
    void unapprovedBookingsThatReachTheirStartTime_expire() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String running = insertBooking(roomId, staff.userId(), hoursFromNow(-1), hoursFromNow(1), "PENDING");
        String ended = insertBooking(roomId, staff.userId(), hoursFromNow(-4), hoursFromNow(-3), "PENDING");
        String upcoming = insertBooking(roomId, staff.userId(), hoursFromNow(5), hoursFromNow(6), "PENDING");

        assertEquals(2, maintenance.expireUnapprovedBookings(100));

        statusOf(staff, running, "CANCELLED");
        statusOf(staff, ended, "CANCELLED");
        statusOf(staff, upcoming, "PENDING");

        mockMvc.perform(get("/api/v1/bookings/" + running)
                        .header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andExpect(jsonPath("$.data.cancellationReason").value("Expired without approval"))
                .andExpect(jsonPath("$.data.canCancel").value(false));
        history(staff, running)
                .andExpect(jsonPath("$.data[0].toStatus").value("CANCELLED"))
                .andExpect(jsonPath("$.data[0].changedById").isEmpty())
                .andExpect(jsonPath("$.data[0].reason").value("Expired without approval"));

        assertEquals(0, maintenance.expireUnapprovedBookings(100));
    }

    @Test
    void anExpiredOccurrence_leavesThePatternOfItsSeries() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String seriesId = insertSeries(roomId, owner.userId());
        String occurrence = insertSeriesBooking(roomId, owner, seriesId, hoursFromNow(-3), hoursFromNow(-2), "PENDING");

        assertEquals(1, maintenance.expireUnapprovedBookings(100));

        Boolean exception = jdbc.queryForObject(
                "select is_exception from booking where id = ?", Boolean.class, UUID.fromString(occurrence));
        assertTrue(Boolean.TRUE.equals(exception));
    }

    @Test
    void bookingsAreProcessedInBatches() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        for (int i = 0; i < 5; i++) {
            insertBooking(roomId, owner.userId(), hoursFromNow(-100 + i * 2L), hoursFromNow(-99 + i * 2L), "CONFIRMED");
        }

        assertEquals(2, maintenance.completeFinishedBookings(2));
        assertEquals(2, maintenance.completeFinishedBookings(2));
        assertEquals(1, maintenance.completeFinishedBookings(2));
        assertEquals(0, maintenance.completeFinishedBookings(2));
    }

    @Test
    void seriesWithNoOpenOccurrenceLeft_areFinished() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);

        String done = insertSeries(roomId, owner.userId());
        insertSeriesBooking(roomId, owner, done, hoursFromNow(-30), hoursFromNow(-29), "COMPLETED");
        insertSeriesBooking(roomId, owner, done, hoursFromNow(-20), hoursFromNow(-19), "CANCELLED");

        String abandoned = insertSeries(roomId, owner.userId());
        insertSeriesBooking(roomId, owner, abandoned, hoursFromNow(-30), hoursFromNow(-29), "CANCELLED");
        insertSeriesBooking(roomId, owner, abandoned, hoursFromNow(-20), hoursFromNow(-19), "CANCELLED");

        String active = insertSeries(roomId, owner.userId());
        insertSeriesBooking(roomId, owner, active, hoursFromNow(-30), hoursFromNow(-29), "COMPLETED");
        insertSeriesBooking(roomId, owner, active, hoursFromNow(50), hoursFromNow(51), "CONFIRMED");

        assertTrue(maintenance.refreshSeriesStatuses() >= 2);

        assertEquals("COMPLETED", seriesStatus(done));
        assertEquals("CANCELLED", seriesStatus(abandoned));
        assertEquals("CONFIRMED", seriesStatus(active));
    }

    @Test
    void twoRunsAtTheSameTime_neverProcessTheSameBookingTwice() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            ids.add(insertBooking(roomId, owner.userId(),
                    hoursFromNow(-100 + i * 2L), hoursFromNow(-99 + i * 2L), "CONFIRMED"));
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
                return maintenance.completeFinishedBookings(100);
            }));
        }
        ready.await();
        go.countDown();

        int processed = 0;
        for (Future<Integer> result : results) {
            processed += result.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        // whichever instance got the lock did all the work, the other one skipped it
        assertEquals(20, processed);
        for (String id : ids) {
            Integer entries = jdbc.queryForObject(
                    "select count(*) from booking_status_history where booking_id = ?",
                    Integer.class, UUID.fromString(id));
            assertEquals(1, entries, "booking " + id + " must have exactly one history entry");
        }
    }

    @Test
    void expiredRefreshTokens_areRemovedAfterAGracePeriod() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        jdbc.update("update refresh_tokens set expires_at = now() - interval '2 days' where user_id = ?",
                UUID.fromString(owner.userId()));
        jdbc.update("update refresh_tokens set expires_at = now() - interval '1 hour' where user_id = ?",
                UUID.fromString(staff.userId()));

        assertTrue(housekeeping.purgeExpiredRefreshTokens() >= 1);

        assertEquals(0, count("select count(*) from refresh_tokens where user_id = ?", UUID.fromString(owner.userId())));
        // expired a moment ago: still inside the grace period
        assertEquals(1, count("select count(*) from refresh_tokens where user_id = ?", UUID.fromString(staff.userId())));
    }

    @Test
    void aFileThatCannotBeDeleted_isRetriedUntilTheStorageIsBack() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Gallery", 10);
        String uploaded = mockMvc.perform(multipart("/api/v1/rooms/" + roomId + "/images")
                        .file(new MockMultipartFile("file", "photo.png", "image/png", PNG_HEADER))
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String imageId = JsonPath.read(uploaded, "$.data.id");
        String url = JsonPath.read(uploaded, "$.data.url");
        String storageKey = url.split("/")[3];

        // the image storage is down while the image is deleted: the database row goes, the file stays behind
        fakeStorage.setFailDeletes(true);
        try {
            mockMvc.perform(delete("/api/v1/rooms/" + roomId + "/images/" + imageId)
                            .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                    .andExpect(status().isOk());
            assertEquals(1, count("select count(*) from pending_file_deletions where storage_key = ?", storageKey));
            assertFalse(fakeStorage.deletedKeys().contains(storageKey));

            // still down: the attempt is counted
            assertEquals(0, fileDeletion.retryPending(20));
            assertEquals(1, count("select attempts from pending_file_deletions where storage_key = ?", storageKey));

            // after too many attempts the row is left alone for a human to look at
            jdbc.update("update pending_file_deletions set attempts = 10 where storage_key = ?", storageKey);
        } finally {
            fakeStorage.setFailDeletes(false);
        }
        assertEquals(0, fileDeletion.retryPending(20));
        assertEquals(1, count("select count(*) from pending_file_deletions where storage_key = ?", storageKey));

        // back to a normal number of attempts, and the storage works again
        jdbc.update("update pending_file_deletions set attempts = 1 where storage_key = ?", storageKey);
        assertEquals(1, fileDeletion.retryPending(20));
        assertEquals(0, count("select count(*) from pending_file_deletions where storage_key = ?", storageKey));
        assertTrue(fakeStorage.deletedKeys().contains(storageKey));
    }

    // ---------- helpers ----------

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private String seriesStatus(String seriesId) {
        return jdbc.queryForObject("select booking_status from booking_series where id = ?",
                String.class, UUID.fromString(seriesId));
    }

    private void statusOf(TestSession actor, String bookingId, String expected) throws Exception {
        mockMvc.perform(get("/api/v1/bookings/" + bookingId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())))
                .andExpect(jsonPath("$.data.status").value(expected));
    }

    private ResultActions history(TestSession actor, String bookingId) throws Exception {
        return mockMvc.perform(get("/api/v1/bookings/" + bookingId + "/history")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    // a series row that the API would have created, inserted directly so the occurrences can be placed freely
    private String insertSeries(String roomId, String userId) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into booking_series (id, meeting_room_id, user_id, title, start_time_of_day, end_time_of_day,
                    series_start_date, series_end_date, frequency, interval_count, booking_status,
                    attendee_count, time_zone)
                values (?, ?, ?, 'Seeded series', time '09:00', time '10:00', current_date, current_date + 5,
                    'DAILY', 1, 'CONFIRMED', 2, 'UTC')
                """, id, UUID.fromString(roomId), UUID.fromString(userId));
        return id.toString();
    }

    private String insertSeriesBooking(String roomId, TestSession organizer, String seriesId,
                                       Instant start, Instant end, String bookingStatus) {
        String bookingId = insertBooking(roomId, organizer.userId(), start, end, bookingStatus);
        jdbc.update("update booking set booking_series_id = ? where id = ?",
                UUID.fromString(seriesId), UUID.fromString(bookingId));
        return bookingId;
    }
}