package com.example.meetingroombooking.booking;

import com.example.meetingroombooking.support.AbstractApiTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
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

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BookingLifecycleApiTest extends AbstractApiTest {

    // 2030-06-03 is a Monday
    private static final String NINE = "2030-06-03T09:00:00Z";
    private static final String TEN = "2030-06-03T10:00:00Z";
    private static final String ELEVEN = "2030-06-03T11:00:00Z";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void bookingsByStaffArePending_andBookingsByAdminsAreConfirmed() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        TestSession admin = createUserAndLogin(owner, "ADMIN");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);

        postBooking(staff, roomId, NINE, TEN, 4)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"));
        postBooking(admin, roomId, TEN, ELEVEN, 4)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        postBooking(owner, roomId, ELEVEN, "2030-06-03T12:00:00Z", 4)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
    }

    @Test
    void admin_confirmsAPendingBooking_andTheHistoryRecordsIt() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, NINE, TEN, 4);

        action(owner, bookingId, "confirm")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        history(staff, bookingId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].fromStatus").isEmpty())
                .andExpect(jsonPath("$.data[0].toStatus").value("PENDING"))
                .andExpect(jsonPath("$.data[0].changedById").value(staff.userId()))
                .andExpect(jsonPath("$.data[1].fromStatus").value("PENDING"))
                .andExpect(jsonPath("$.data[1].toStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.data[1].changedById").value(owner.userId()));
    }

    @Test
    void staff_cannotConfirmRejectCompleteOrMarkNoShow_notEvenTheirOwnBooking() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, NINE, TEN, 4);

        action(staff, bookingId, "confirm").andExpect(status().isForbidden());
        reject(staff, bookingId, "{\"reason\":\"no\"}").andExpect(status().isForbidden());
        action(staff, bookingId, "complete").andExpect(status().isForbidden());
        action(staff, bookingId, "no-show").andExpect(status().isForbidden());
    }

    @Test
    void confirm_failsWhenTheBookingIsNotPending() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, NINE, TEN, 4);

        action(owner, bookingId, "confirm").andExpect(status().isOk());
        action(owner, bookingId, "confirm")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_BOOKING_STATE"))
                .andExpect(jsonPath("$.message").value("A booking cannot change from CONFIRMED to CONFIRMED"));
    }

    @Test
    void reject_requiresAReason_andFreesTheSlot() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, NINE, TEN, 4);

        reject(owner, bookingId, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        reject(owner, bookingId, "{\"reason\":\"   \"}").andExpect(status().isBadRequest());

        reject(owner, bookingId, "{\"reason\":\"Room is reserved for the board\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.cancellationReason").value("Room is reserved for the board"));

        // the slot can be booked again
        postBooking(staff, roomId, NINE, TEN, 4).andExpect(status().isCreated());

        history(staff, bookingId)
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[1].toStatus").value("CANCELLED"))
                .andExpect(jsonPath("$.data[1].reason").value("Room is reserved for the board"))
                .andExpect(jsonPath("$.data[1].changedById").value(owner.userId()));
    }

    @Test
    void reject_onlyAppliesToPendingBookings() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String confirmed = createBooking(owner, roomId, NINE, TEN, 4);

        reject(owner, confirmed, "{\"reason\":\"changed my mind\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", startsWith("Only pending bookings can be rejected")));
    }

    @Test
    void confirm_isRefusedOnceTheBookingHasStarted_butRejectStillWorks() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = insertBooking(roomId, staff.userId(), hoursFromNow(-2), hoursFromNow(-1), "PENDING");

        action(owner, bookingId, "confirm")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The booking has already started, so it can only be rejected"));
        reject(owner, bookingId, "{\"reason\":\"nobody approved it in time\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }

    @Test
    void complete_needsAConfirmedBookingThatHasEnded() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String finished = insertBooking(roomId, owner.userId(), hoursFromNow(-3), hoursFromNow(-2), "CONFIRMED");
        String upcoming = createBooking(owner, roomId, NINE, TEN, 4);
        String pendingPast = insertBooking(roomId, owner.userId(), hoursFromNow(-6), hoursFromNow(-5), "PENDING");

        action(owner, finished, "complete")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));
        action(owner, upcoming, "complete")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A booking can only be completed after it has ended"));
        action(owner, pendingPast, "complete")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A booking cannot change from PENDING to COMPLETED"));
    }

    @Test
    void noShow_needsAConfirmedBookingThatHasStarted() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String started = insertBooking(roomId, owner.userId(), hoursFromNow(-1), hoursFromNow(1), "CONFIRMED");
        String upcoming = createBooking(owner, roomId, NINE, TEN, 4);

        action(owner, started, "no-show")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("NO_SHOW"));
        action(owner, upcoming, "no-show")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A booking can only be marked as no-show after it has started"));
    }

    @Test
    void finishedBookings_cannotChangeStatusAgain() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = insertBooking(roomId, owner.userId(), hoursFromNow(-3), hoursFromNow(-2), "CONFIRMED");
        action(owner, bookingId, "complete").andExpect(status().isOk());

        action(owner, bookingId, "confirm").andExpect(status().isConflict());
        action(owner, bookingId, "no-show").andExpect(status().isConflict());
        action(owner, bookingId, "complete").andExpect(status().isConflict());
        reject(owner, bookingId, "{\"reason\":\"too late\"}").andExpect(status().isConflict());
    }

    @Test
    void adminOfAnotherOrganization_getsNotFound() throws Exception {
        TestSession orgA = registerOrganization();
        TestSession orgB = registerOrganization();
        TestSession staffA = createUserAndLogin(orgA, "STAFF");
        String roomId = createRoom(orgA, defaultBranchId(orgA), "Room A", 10);
        String bookingId = createBooking(staffA, roomId, NINE, TEN, 4);

        action(orgB, bookingId, "confirm").andExpect(status().isNotFound());
        reject(orgB, bookingId, "{\"reason\":\"hostile\"}").andExpect(status().isNotFound());
        action(orgB, bookingId, "complete").andExpect(status().isNotFound());
        action(orgB, bookingId, "no-show").andExpect(status().isNotFound());
        history(orgB, bookingId).andExpect(status().isNotFound());
    }

    @Test
    void aDemotedAdmin_losesTheRightImmediately_evenWithAStillValidToken() throws Exception {
        TestSession owner = registerOrganization();
        TestSession admin = createUserAndLogin(owner, "ADMIN");
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, NINE, TEN, 4);

        mockMvc.perform(put("/api/v1/users/" + admin.userId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Demoted\",\"role\":\"STAFF\"}"))
                .andExpect(status().isOk());

        // the old access token still says ADMIN, but the role is read from the database
        action(admin, bookingId, "confirm")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void history_isVisibleToTheBookingOwnerAndAdminsOnly() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        TestSession otherStaff = createUserAndLogin(owner, "STAFF");
        TestSession admin = createUserAndLogin(owner, "ADMIN");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, NINE, TEN, 4);

        history(staff, bookingId).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1));
        history(admin, bookingId).andExpect(status().isOk());
        history(owner, bookingId).andExpect(status().isOk());
        history(otherStaff, bookingId).andExpect(status().isNotFound());
    }

    @Test
    void concurrentConfirms_onlyOneSucceeds() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, NINE, TEN, 4);

        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return action(owner, bookingId, "confirm").andReturn().getResponse().getStatus();
            }));
        }
        ready.await();
        go.countDown();

        List<Integer> codes = new ArrayList<>();
        for (Future<Integer> result : results) {
            codes.add(result.get(60, TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertEquals(1, codes.stream().filter(code -> code == 200).count(), "exactly one confirm wins, got " + codes);
        assertEquals(threads - 1, codes.stream().filter(code -> code == 409).count(),
                "the others get 409, got " + codes);
        history(owner, bookingId).andExpect(jsonPath("$.data.length()").value(2));
    }

    private ResultActions action(TestSession actor, String bookingId, String action) throws Exception {
        return mockMvc.perform(post("/api/v1/bookings/" + bookingId + "/" + action)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    private ResultActions reject(TestSession actor, String bookingId, String json) throws Exception {
        return mockMvc.perform(post("/api/v1/bookings/" + bookingId + "/reject")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions history(TestSession actor, String bookingId) throws Exception {
        return mockMvc.perform(get("/api/v1/bookings/" + bookingId + "/history")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    private Instant hoursFromNow(long hours) {
        return Instant.now().plus(Duration.ofHours(hours));
    }

    // bookings in the past cannot be created through the API, so they are inserted directly
    private String insertBooking(String roomId, String userId, Instant start, Instant end, String bookingStatus) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                insert into booking (id, meeting_room_id, user_id, title, start_time, end_time, booking_status)
                values (?, ?, ?, 'Seeded booking', ?::timestamptz, ?::timestamptz, ?)
                """, id, UUID.fromString(roomId), UUID.fromString(userId),
                start.toString(), end.toString(), bookingStatus);
        return id.toString();
    }
}