package com.example.meetingroombooking.booking;

import com.example.meetingroombooking.support.AbstractApiTest;
import org.junit.jupiter.api.Test;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BookingRescheduleApiTest extends AbstractApiTest {

    @Test
    void owner_movesAPendingBooking_statusStaysPending_andTheMoveIsRecorded() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, at(9), at(10), 4);

        reschedule(staff, bookingId, roomId, at(10), at(11), 6)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.title").value("Moved meeting"))
                .andExpect(jsonPath("$.data.attendeeCount").value(6))
                .andExpect(jsonPath("$.data.startTime", startsWith("2030-06-03T10:00")))
                .andExpect(jsonPath("$.data.endTime", startsWith("2030-06-03T11:00")));

        history(staff, bookingId)
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[1].fromStatus").value("PENDING"))
                .andExpect(jsonPath("$.data[1].toStatus").value("PENDING"))
                .andExpect(jsonPath("$.data[1].changedById").value(staff.userId()))
                .andExpect(jsonPath("$.data[1].reason", startsWith("Rescheduled from")));
    }

    @Test
    void ownerMovingAConfirmedBooking_sendsItBackForApproval() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, at(9), at(10), 4);
        confirm(owner, bookingId);

        reschedule(staff, bookingId, roomId, at(10), at(11), 4)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        history(staff, bookingId)
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[2].fromStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.data[2].toStatus").value("PENDING"))
                .andExpect(jsonPath("$.data[2].changedById").value(staff.userId()))
                .andExpect(jsonPath("$.data[2].reason", containsString("approval reset")));

        // the admin can approve the new slot
        confirm(owner, bookingId);
    }

    @Test
    void adminMovingABooking_keepsItsStatus() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String confirmed = createBooking(staff, roomId, at(9), at(10), 4);
        confirm(owner, confirmed);
        String pending = createBooking(staff, roomId, at(11), at(12), 4);
        String adminsOwn = createBooking(owner, roomId, at(13), at(14), 4);

        reschedule(owner, confirmed, roomId, at(15), at(16), 4)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        reschedule(owner, pending, roomId, at(17), at(18), 4)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));
        reschedule(owner, adminsOwn, roomId, at(19), at(20), 4)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        history(staff, confirmed)
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[2].fromStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.data[2].toStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.data[2].changedById").value(owner.userId()));
    }

    @Test
    void changingOnlyTheTextOrAttendees_keepsTheApproval_andWritesNoHistory() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, at(9), at(10), 4);
        confirm(owner, bookingId);

        send(staff, bookingId, json(roomId, "Renamed meeting", at(9), at(10), 7))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.title").value("Renamed meeting"))
                .andExpect(jsonPath("$.data.attendeeCount").value(7));

        history(staff, bookingId).andExpect(jsonPath("$.data.length()").value(2));
    }

    @Test
    void booking_canMoveToAnotherRoom() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String branchId = defaultBranchId(owner);
        String roomA = createRoom(owner, branchId, "Room A", 10);
        String roomB = createRoom(owner, branchId, "Room B", 4);
        String bookingId = createBooking(staff, roomA, at(9), at(10), 4);
        createBooking(owner, roomB, at(10), at(11), 4);

        reschedule(staff, bookingId, roomB, at(9), at(10), 4)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roomId").value(roomB))
                .andExpect(jsonPath("$.data.roomName").value("Room B"));

        // the old slot in Room A is free again
        postBooking(staff, roomA, at(9), at(10), 4).andExpect(status().isCreated());

        // the new room's capacity and bookings apply
        reschedule(staff, bookingId, roomB, at(12), at(13), 5)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The room holds at most 4 people"));
        reschedule(staff, bookingId, roomB, at(10), at(11), 4)
                .andExpect(status().isConflict());
    }

    @Test
    void moveOntoAnOccupiedSlot_isRejected_andLeavesTheBookingUntouched() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, at(9), at(10), 4);
        createBooking(owner, roomId, at(10), at(11), 4);

        reschedule(staff, bookingId, roomId, "2030-06-03T09:30:00Z", "2030-06-03T10:30:00Z", 4)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BOOKING_CONFLICT"));

        getBooking(staff, bookingId)
                .andExpect(jsonPath("$.data.startTime", startsWith("2030-06-03T09:00")))
                .andExpect(jsonPath("$.data.title").value("Team sync"));
        history(staff, bookingId).andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void aBooking_doesNotConflictWithItself() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, at(9), at(10), 4);

        // the new slot overlaps the old slot of the very same booking
        reschedule(staff, bookingId, roomId, "2030-06-03T09:30:00Z", "2030-06-03T10:30:00Z", 4)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.startTime", startsWith("2030-06-03T09:30")));
    }

    @Test
    void theSameValidationsAsCreateApply() throws Exception {
        // a freshly registered organization keeps the default week: Monday-Friday 09:00-18:00 (UTC)
        TestSession owner = registerOrganizationRaw();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(owner, roomId, at(9), at(10), 4);

        reschedule(owner, bookingId, roomId, at(11), at(10), 4)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("endTime must be after startTime"));
        reschedule(owner, bookingId, roomId, "2020-06-03T09:00:00Z", "2020-06-03T10:00:00Z", 4)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Booking must start in the future"));
        reschedule(owner, bookingId, roomId, at(9), "2030-06-03T09:10:00Z", 4)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A booking must last at least 15 minutes"));
        reschedule(owner, bookingId, roomId, at(11), at(12), 11)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The room holds at most 10 people"));
        reschedule(owner, bookingId, roomId, at(7), at(8), 4)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", startsWith("The booking must be within the branch working hours")));
        reschedule(owner, bookingId, roomId, "2030-06-01T10:00:00Z", "2030-06-01T11:00:00Z", 4)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The branch is closed on SATURDAY"));

        getBooking(owner, bookingId)
                .andExpect(jsonPath("$.data.startTime", startsWith("2030-06-03T09:00")));
    }

    @Test
    void requiredFieldsAreValidated() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(owner, roomId, at(9), at(10), 4);

        send(owner, bookingId, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(5));
    }

    @Test
    void onlyPendingAndConfirmedBookingsCanBeMoved() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);

        for (String closed : List.of("CANCELLED", "COMPLETED", "NO_SHOW")) {
            String id = insertBooking(roomId, staff.userId(), hoursFromNow(48), hoursFromNow(49), closed);
            reschedule(staff, id, roomId, at(9), at(10), 4)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("INVALID_BOOKING_STATE"))
                    .andExpect(jsonPath("$.message").value(
                            "Only pending or confirmed bookings can be rescheduled (current status: " + closed + ")"));
        }
    }

    @Test
    void aBookingThatHasStarted_cannotBeMoved_byAnyone() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String running = insertBooking(roomId, staff.userId(), hoursFromNow(-1), hoursFromNow(1), "CONFIRMED");

        reschedule(owner, running, roomId, at(9), at(10), 4)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A booking that has already started cannot be rescheduled"));
        reschedule(staff, running, roomId, at(9), at(10), 4)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A booking that has already started cannot be rescheduled"));
    }

    @Test
    void ownerCannotMoveWithinTheCutoff_butAnAdminCan() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        Instant soon = Instant.now().plus(Duration.ofMinutes(30));
        String bookingId = insertBooking(roomId, staff.userId(), soon, soon.plus(Duration.ofHours(1)), "CONFIRMED");

        reschedule(staff, bookingId, roomId, at(9), at(10), 4)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BOOKING_CUTOFF_PASSED"))
                .andExpect(jsonPath("$.message")
                        .value("A booking can only be rescheduled up to 60 minutes before it starts"));

        reschedule(owner, bookingId, roomId, at(9), at(10), 4)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
    }

    @Test
    void otherUsersAndOrganizations_cannotMoveSomeoneElsesBooking() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        TestSession otherStaff = createUserAndLogin(owner, "STAFF");
        TestSession otherOrg = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, at(9), at(10), 4);

        reschedule(otherStaff, bookingId, roomId, at(11), at(12), 4).andExpect(status().isNotFound());
        reschedule(otherOrg, bookingId, roomId, at(11), at(12), 4).andExpect(status().isNotFound());

        getBooking(staff, bookingId)
                .andExpect(jsonPath("$.data.startTime", startsWith("2030-06-03T09:00")));
    }

    @Test
    void targetRoom_mustBeActive_andBelongToTheSameOrganization() throws Exception {
        TestSession orgA = registerOrganization();
        TestSession orgB = registerOrganization();
        TestSession staffA = createUserAndLogin(orgA, "STAFF");
        String branchA = defaultBranchId(orgA);
        String roomA = createRoom(orgA, branchA, "Room A", 10);
        String closedRoom = createRoom(orgA, branchA, "Closed Room", 10);
        setRoomStatus(orgA, closedRoom, "INACTIVE").andExpect(status().isOk());
        String roomOfB = createRoom(orgB, defaultBranchId(orgB), "Room B", 10);
        String bookingId = createBooking(staffA, roomA, at(9), at(10), 4);

        reschedule(staffA, bookingId, closedRoom, at(11), at(12), 4).andExpect(status().isNotFound());
        reschedule(staffA, bookingId, roomOfB, at(11), at(12), 4).andExpect(status().isNotFound());
        reschedule(staffA, bookingId, UUID.randomUUID().toString(), at(11), at(12), 4)
                .andExpect(status().isNotFound());
    }

    @Test
    void concurrentMovesOntoTheSameSlot_onlyOneSucceeds() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Hot Room", 10);

        int threads = 4;
        List<String> bookingIds = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            bookingIds.add(createBooking(owner, roomId, at(9 + i), at(10 + i), 4));
        }

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (String id : bookingIds) {
            results.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return reschedule(owner, id, roomId, at(14), at(15), 4)
                        .andReturn().getResponse().getStatus();
            }));
        }
        ready.await();
        go.countDown();

        List<Integer> codes = new ArrayList<>();
        for (Future<Integer> result : results) {
            codes.add(result.get(60, TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertEquals(1, codes.stream().filter(code -> code == 200).count(), "exactly one move wins, got " + codes);
        assertEquals(threads - 1, codes.stream().filter(code -> code == 409).count(),
                "the others get 409, got " + codes);
    }

    // 2030-06-03 is a Monday
    private static String at(int hour) {
        return "2030-06-03T%02d:00:00Z".formatted(hour);
    }

    private String json(String roomId, String title, String start, String end, int attendees) {
        return """
                {"roomId":"%s","title":"%s","purpose":"Rescheduled",
                 "startTime":"%s","endTime":"%s","attendeeCount":%d}
                """.formatted(roomId, title, start, end, attendees);
    }

    private ResultActions send(TestSession actor, String bookingId, String json) throws Exception {
        return mockMvc.perform(put("/api/v1/bookings/" + bookingId)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions reschedule(TestSession actor, String bookingId, String roomId,
                                     String start, String end, int attendees) throws Exception {
        return send(actor, bookingId, json(roomId, "Moved meeting", start, end, attendees));
    }

    private void confirm(TestSession admin, String bookingId) throws Exception {
        mockMvc.perform(post("/api/v1/bookings/" + bookingId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.accessToken())))
                .andExpect(status().isOk());
    }

    private ResultActions history(TestSession actor, String bookingId) throws Exception {
        return mockMvc.perform(get("/api/v1/bookings/" + bookingId + "/history")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    private ResultActions getBooking(TestSession actor, String bookingId) throws Exception {
        return mockMvc.perform(get("/api/v1/bookings/" + bookingId)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }
}