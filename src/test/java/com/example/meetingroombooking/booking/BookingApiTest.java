package com.example.meetingroombooking.booking;

import com.example.meetingroombooking.support.AbstractApiTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BookingApiTest extends AbstractApiTest {

    // 2030-06-03 is a Monday
    private static final String NINE = "2030-06-03T09:00:00Z";
    private static final String TEN = "2030-06-03T10:00:00Z";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void createBooking_returnsAPendingBooking() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Board Room", 10);

        postBooking(owner, roomId, NINE, TEN, 4)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.title").value("Team sync"))
                .andExpect(jsonPath("$.data.roomId").value(roomId))
                .andExpect(jsonPath("$.data.roomName").value("Board Room"))
                .andExpect(jsonPath("$.data.userId").value(owner.userId()))
                .andExpect(jsonPath("$.data.attendeeCount").value(4))
                .andExpect(jsonPath("$.data.startTime", startsWith("2030-06-03T09:00")))
                .andExpect(jsonPath("$.data.endTime", startsWith("2030-06-03T10:00")));
    }

    @Test
    void overlappingBookings_areRejected_butBackToBackOnesAreAllowed() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        postBooking(owner, roomId, NINE, TEN, 4).andExpect(status().isCreated());

        String[][] overlapping = {
                {"2030-06-03T09:00:00Z", "2030-06-03T10:00:00Z"},  // identical
                {"2030-06-03T08:30:00Z", "2030-06-03T09:30:00Z"},  // overlaps the start
                {"2030-06-03T09:30:00Z", "2030-06-03T10:30:00Z"},  // overlaps the end
                {"2030-06-03T09:15:00Z", "2030-06-03T09:45:00Z"},  // inside
                {"2030-06-03T08:00:00Z", "2030-06-03T11:00:00Z"}   // encloses
        };
        for (String[] slot : overlapping) {
            postBooking(owner, roomId, slot[0], slot[1], 4)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("BOOKING_CONFLICT"));
        }

        postBooking(owner, roomId, "2030-06-03T08:00:00Z", NINE, 4).andExpect(status().isCreated());
        postBooking(owner, roomId, TEN, "2030-06-03T11:00:00Z", 4).andExpect(status().isCreated());
    }

    @Test
    void sameSlotInAnotherRoom_isAllowed() throws Exception {
        TestSession owner = registerOrganization();
        String branchId = defaultBranchId(owner);
        String roomA = createRoom(owner, branchId, "Room A", 10);
        String roomB = createRoom(owner, branchId, "Room B", 10);

        postBooking(owner, roomA, NINE, TEN, 4).andExpect(status().isCreated());
        postBooking(owner, roomB, NINE, TEN, 4).andExpect(status().isCreated());
    }

    @Test
    void cancelledBooking_doesNotBlockTheSlot() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(owner, roomId, NINE, TEN, 4);

        // there is no cancel endpoint yet (Day 18)
        jdbcTemplate.update("update booking set booking_status = 'CANCELLED' where id = ?",
                UUID.fromString(bookingId));

        postBooking(owner, roomId, NINE, TEN, 4).andExpect(status().isCreated());
    }

    @Test
    void invalidRequests_return400() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);

        mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(5));

        postBooking(owner, roomId, NINE, TEN, 0)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        postBooking(owner, roomId, TEN, NINE, 4)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("endTime must be after startTime"));

        postBooking(owner, roomId, "2020-06-03T09:00:00Z", "2020-06-03T10:00:00Z", 4)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Booking must start in the future"));

        postBooking(owner, roomId, NINE, "2030-06-03T09:10:00Z", 4)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A booking must last at least 15 minutes"));

        postBooking(owner, roomId, NINE, TEN, 11)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The room holds at most 10 people"));
    }

    @Test
    void bookingMustFitTheBranchWorkingHours() throws Exception {
        // a freshly registered organization keeps the default week: Monday-Friday 09:00-18:00 (UTC)
        TestSession owner = registerOrganizationRaw();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);

        postBooking(owner, roomId, "2030-06-03T08:00:00Z", "2030-06-03T09:30:00Z", 4)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", startsWith("The booking must be within the branch working hours")));

        postBooking(owner, roomId, "2030-06-03T17:30:00Z", "2030-06-03T18:30:00Z", 4)
                .andExpect(status().isBadRequest());

        postBooking(owner, roomId, "2030-06-01T10:00:00Z", "2030-06-01T11:00:00Z", 4)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The branch is closed on SATURDAY"));

        postBooking(owner, roomId, "2030-06-03T23:00:00Z", "2030-06-04T01:00:00Z", 4)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A booking must start and end on the same day"));

        // the whole opening day is allowed
        postBooking(owner, roomId, "2030-06-03T09:00:00Z", "2030-06-03T18:00:00Z", 4)
                .andExpect(status().isCreated());
    }

    @Test
    void inactiveRoom_cannotBeBooked() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Closed Room", 10);
        setRoomStatus(owner, roomId, "INACTIVE").andExpect(status().isOk());

        postBooking(owner, roomId, NINE, TEN, 4).andExpect(status().isNotFound());
    }

    @Test
    void roomOfAnotherOrganization_cannotBeBooked() throws Exception {
        TestSession orgA = registerOrganization();
        TestSession orgB = registerOrganization();
        String roomOfA = createRoom(orgA, defaultBranchId(orgA), "Secret Room", 10);

        postBooking(orgB, roomOfA, NINE, TEN, 4).andExpect(status().isNotFound());
    }

    @Test
    void staffAndCustomers_canBook() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        TestSession customer = createUserAndLogin(owner, "CUSTOMER");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);

        postBooking(staff, roomId, NINE, TEN, 4)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.userId").value(staff.userId()));
        postBooking(customer, roomId, TEN, "2030-06-03T11:00:00Z", 4)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.userId").value(customer.userId()));
    }

    @Test
    void getBooking_isLimitedToItsOwnerAndAdmins() throws Exception {
        TestSession owner = registerOrganization();
        TestSession admin = createUserAndLogin(owner, "ADMIN");
        TestSession staff = createUserAndLogin(owner, "STAFF");
        TestSession otherStaff = createUserAndLogin(owner, "STAFF");
        TestSession otherOrg = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, NINE, TEN, 4);

        getBooking(staff, bookingId).andExpect(status().isOk());
        getBooking(admin, bookingId).andExpect(status().isOk());
        getBooking(owner, bookingId).andExpect(status().isOk());
        getBooking(otherStaff, bookingId).andExpect(status().isNotFound());
        getBooking(otherOrg, bookingId).andExpect(status().isNotFound());
    }

    @Test
    void deactivatedUser_cannotBook_evenWithAStillValidToken() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);

        mockMvc.perform(patch("/api/v1/users/" + staff.userId() + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isOk());

        postBooking(staff, roomId, NINE, TEN, 4)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("User no longer exists or is inactive"));
    }

    @Test
    void concurrentRequestsForTheSameSlot_onlyOneSucceeds() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Hot Room", 10);

        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return postBooking(owner, roomId, NINE, TEN, 4)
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

        long created = codes.stream().filter(code -> code == 201).count();
        long conflicts = codes.stream().filter(code -> code == 409).count();
        assertEquals(1, created, "exactly one booking must win, got " + codes);
        assertEquals(threads - 1, conflicts, "every other request must be rejected with 409, got " + codes);
    }

    private ResultActions postBooking(TestSession actor, String roomId, String start, String end, int attendees)
            throws Exception {
        String body = """
                {"roomId":"%s","title":"Team sync","purpose":"Weekly meeting",
                 "startTime":"%s","endTime":"%s","attendeeCount":%d}
                """.formatted(roomId, start, end, attendees);
        return mockMvc.perform(post("/api/v1/bookings")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private String createBooking(TestSession actor, String roomId, String start, String end, int attendees)
            throws Exception {
        String response = postBooking(actor, roomId, start, end, attendees)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data.id");
    }

    private ResultActions getBooking(TestSession actor, String bookingId) throws Exception {
        return mockMvc.perform(get("/api/v1/bookings/" + bookingId)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }
}