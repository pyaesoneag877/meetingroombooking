package com.example.meetingroombooking.booking;

import com.example.meetingroombooking.support.AbstractApiTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BookingSeriesApiTest extends AbstractApiTest {

    // 2030-06-03 is a Monday, 2030-06-01 a Saturday

    @Test
    void weeklySeries_createsOneBookingPerOccurrence_andBlocksTheSlots() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);

        String response = postSeries(staff, weekly(roomId, "2030-06-03", "2030-06-16", "MONDAY", "WEDNESDAY"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.dryRun").value(false))
                .andExpect(jsonPath("$.data.available").value(4))
                .andExpect(jsonPath("$.data.skipped").value(0))
                .andExpect(jsonPath("$.data.series.status").value("PENDING"))
                .andExpect(jsonPath("$.data.series.frequency").value("WEEKLY"))
                .andExpect(jsonPath("$.data.series.daysOfWeek.length()").value(2))
                .andExpect(jsonPath("$.data.series.startTime", startsWith("09:00")))
                .andExpect(jsonPath("$.data.series.occurrences.length()").value(4))
                .andExpect(jsonPath("$.data.series.occurrences[0].startTime", startsWith("2030-06-03T09:00")))
                .andExpect(jsonPath("$.data.series.occurrences[1].startTime", startsWith("2030-06-05T09:00")))
                .andExpect(jsonPath("$.data.series.occurrences[2].startTime", startsWith("2030-06-10T09:00")))
                .andExpect(jsonPath("$.data.series.occurrences[3].startTime", startsWith("2030-06-12T09:00")))
                .andExpect(jsonPath("$.data.series.occurrences[0].status").value("PENDING"))
                .andExpect(jsonPath("$.data.series.occurrences[0].seriesException").value(false))
                .andReturn().getResponse().getContentAsString();
        String seriesId = JsonPath.read(response, "$.data.series.id");

        postBooking(owner, roomId, "2030-06-05T09:00:00Z", "2030-06-05T10:00:00Z", 2)
                .andExpect(status().isConflict());
        myBookings(staff)
                .andExpect(jsonPath("$.data.totalElements").value(4))
                .andExpect(jsonPath("$.data.content[0].seriesId").value(seriesId));
        getSeries(staff, seriesId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.occurrences.length()").value(4));
    }

    @Test
    void aSeriesCreatedByAnAdmin_isConfirmedRightAway() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);

        postSeries(owner, daily(roomId, "2030-06-03", "2030-06-05", ""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.series.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.series.occurrences.length()").value(3))
                .andExpect(jsonPath("$.data.series.occurrences[2].status").value("CONFIRMED"));
    }

    @Test
    void dryRun_reportsEachOccurrence_andCreatesNothing() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        createBooking(owner, roomId, "2030-06-05T09:00:00Z", "2030-06-05T10:00:00Z", 2);

        postSeries(staff, weeklyWithExtra(roomId, "2030-06-03", "2030-06-16", ",\"dryRun\":true", "MONDAY", "WEDNESDAY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dryRun").value(true))
                .andExpect(jsonPath("$.data.series").isEmpty())
                .andExpect(jsonPath("$.data.available").value(3))
                .andExpect(jsonPath("$.data.skipped").value(1))
                .andExpect(jsonPath("$.data.plan.length()").value(4))
                .andExpect(jsonPath("$.data.plan[0].status").value("AVAILABLE"))
                .andExpect(jsonPath("$.data.plan[1].date").value("2030-06-05"))
                .andExpect(jsonPath("$.data.plan[1].status").value("CONFLICT"));

        myBookings(staff).andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void conflicts_failTheWholeSeries_unlessSkipConflictsIsSet() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        createBooking(owner, roomId, "2030-06-05T09:00:00Z", "2030-06-05T10:00:00Z", 2);

        postSeries(staff, weekly(roomId, "2030-06-03", "2030-06-16", "MONDAY", "WEDNESDAY"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SERIES_CONFLICT"))
                .andExpect(jsonPath("$.message", startsWith("1 of 4 occurrences cannot be booked")))
                .andExpect(jsonPath("$.message", containsString("2030-06-05 CONFLICT")));
        myBookings(staff).andExpect(jsonPath("$.data.totalElements").value(0));

        postSeries(staff, weeklyWithExtra(roomId, "2030-06-03", "2030-06-16", ",\"skipConflicts\":true", "MONDAY", "WEDNESDAY"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.available").value(3))
                .andExpect(jsonPath("$.data.skipped").value(1))
                .andExpect(jsonPath("$.data.series.occurrences.length()").value(3))
                .andExpect(jsonPath("$.data.plan[1].status").value("CONFLICT"));
        myBookings(staff).andExpect(jsonPath("$.data.totalElements").value(3));
    }

    @Test
    void aSeriesInThePast_cannotBeBooked_evenWithSkipConflicts() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);

        postSeries(owner, weeklyWithExtra(roomId, "2020-06-01", "2020-06-10", ",\"skipConflicts\":true", "MONDAY", "WEDNESDAY"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", startsWith("None of the 4 occurrences can be booked")))
                .andExpect(jsonPath("$.message", containsString("PAST")));
    }

    @Test
    void invalidRules_areRejected() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);

        postSeries(owner, daily(roomId, "2030-06-03", "2030-06-10", ",\"daysOfWeek\":[\"MONDAY\"]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("daysOfWeek is only used with WEEKLY series"));
        postSeries(owner, series(roomId, "WEEKLY", "2030-06-03", "2030-06-10", 1, ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("WEEKLY series need at least one day in daysOfWeek"));
        postSeries(owner, daily(roomId, "2030-06-10", "2030-06-03", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("endDate must not be before startDate"));
        postSeries(owner, daily(roomId, "2030-06-03", "2031-06-05", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A series can span at most one year"));
        postSeries(owner, daily(roomId, "2030-06-03", "2030-09-30", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", startsWith("A series can have at most 52 occurrences")));
        postSeries(owner, daily(roomId, "2030-06-03", "2030-06-05", "")
                .replace("\"endTime\":\"10:00\"", "\"endTime\":\"08:00\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("endTime must be after startTime"));
        postSeries(owner, daily(roomId, "2030-06-03", "2030-06-05", "")
                .replace("\"endTime\":\"10:00\"", "\"endTime\":\"09:10\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A booking must last at least 15 minutes"));
        postSeries(owner, series(roomId, "DAILY", "2030-06-03", "2030-06-05", 0, ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        postSeries(owner, series(roomId, "DAILY", "2030-06-03", "2030-06-05", 53, ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        postSeries(owner, daily(roomId, "2030-06-03", "2030-06-05", "").replace("\"attendeeCount\":2", "\"attendeeCount\":11"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The room holds at most 10 people"));
        postSeries(owner, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(8));
        postSeries(owner, daily(roomId, "2030-06-03", "2030-06-05", "").replace("DAILY", "YEARLY"))
                .andExpect(status().isBadRequest());

        myBookings(owner).andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void theRoom_mustBeActiveAndOfTheSameOrganization() throws Exception {
        TestSession owner = registerOrganization();
        TestSession otherOrg = registerOrganization();
        String closed = createRoom(owner, defaultBranchId(owner), "Closed Room", 10);
        setRoomStatus(owner, closed, "INACTIVE").andExpect(status().isOk());
        String foreignRoom = createRoom(otherOrg, defaultBranchId(otherOrg), "Foreign", 10);

        postSeries(owner, daily(closed, "2030-06-03", "2030-06-05", "")).andExpect(status().isNotFound());
        postSeries(owner, daily(foreignRoom, "2030-06-03", "2030-06-05", "")).andExpect(status().isNotFound());
        postSeries(owner, daily(UUID.randomUUID().toString(), "2030-06-03", "2030-06-05", ""))
                .andExpect(status().isNotFound());
    }

    @Test
    void occurrencesOutsideTheWorkingHours_areClosed() throws Exception {
        // a freshly registered organization keeps the default week: Monday-Friday 09:00-18:00 (UTC)
        TestSession owner = registerOrganizationRaw();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);

        postSeries(owner, weekly(roomId, "2030-06-03", "2030-06-16", "MONDAY", "SATURDAY"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", startsWith("2 of 4 occurrences cannot be booked")))
                .andExpect(jsonPath("$.message", containsString("2030-06-08 CLOSED")));

        postSeries(owner, weeklyWithExtra(roomId, "2030-06-03", "2030-06-16", ",\"skipConflicts\":true", "MONDAY", "SATURDAY"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.series.occurrences.length()").value(2))
                .andExpect(jsonPath("$.data.plan[1].date").value("2030-06-08"))
                .andExpect(jsonPath("$.data.plan[1].status").value("CLOSED"));
    }

    @Test
    void timesAreReadInTheOrganizationsTimeZone() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        mockMvc.perform(put("/api/v1/organization")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"organizationName\":\"Yangon Co\",\"timeZone\":\"Asia/Yangon\"}"))
                .andExpect(status().isOk());

        // 09:00 in Yangon (UTC+6:30) is 02:30 UTC
        postSeries(owner, daily(roomId, "2030-06-03", "2030-06-03", ""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.series.timeZone").value("Asia/Yangon"))
                .andExpect(jsonPath("$.data.series.occurrences[0].startTime", startsWith("2030-06-03T02:30")))
                .andExpect(jsonPath("$.data.series.occurrences[0].endTime", startsWith("2030-06-03T03:30")));
    }

    @Test
    void organizer_cancelsTheWholeSeries_andIndividuallyCancelledOccurrencesAreLeftAlone() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String response = postSeries(staff, weekly(roomId, "2030-06-03", "2030-06-16", "MONDAY", "WEDNESDAY"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String seriesId = JsonPath.read(response, "$.data.series.id");
        String firstOccurrence = JsonPath.read(response, "$.data.series.occurrences[0].id");

        cancelBooking(staff, firstOccurrence, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.seriesException").value(true));

        cancelSeries(staff, seriesId, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.affected").value(3))
                .andExpect(jsonPath("$.data.skipped").value(0))
                .andExpect(jsonPath("$.data.series.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.series.occurrences[1].status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.series.occurrences[3].status").value("CANCELLED"));

        // the slots are free again and the second cancel is refused
        postBooking(staff, roomId, "2030-06-05T09:00:00Z", "2030-06-05T10:00:00Z", 2).andExpect(status().isCreated());
        cancelSeries(staff, seriesId, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The series is already cancelled"));

        String occurrenceId = JsonPath.read(response, "$.data.series.occurrences[2].id");
        mockMvc.perform(get("/api/v1/bookings/" + occurrenceId + "/history")
                        .header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[1].toStatus").value("CANCELLED"));
    }

    @Test
    void anAdminCancellingSomeoneElsesSeries_needsAReason() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String response = postSeries(staff, daily(roomId, "2030-06-03", "2030-06-05", ""))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String seriesId = JsonPath.read(response, "$.data.series.id");

        cancelSeries(owner, seriesId, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A reason is required when cancelling someone else's series"));
        cancelSeries(owner, seriesId, "The room is being renovated")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.affected").value(3))
                .andExpect(jsonPath("$.data.series.occurrences[0].cancellationReason")
                        .value("The room is being renovated"));
    }

    @Test
    void organizerCannotCancelOccurrencesInsideTheCutoff_theyStayBooked() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String seriesId = insertSeries(roomId, staff.userId());
        Instant soon = Instant.now().plus(Duration.ofMinutes(30));
        Instant later = Instant.now().plus(Duration.ofHours(5));
        Instant far = Instant.now().plus(Duration.ofHours(48));
        String insideCutoff = insertOccurrence(roomId, staff, seriesId, soon);
        String beforeCutoff = insertOccurrence(roomId, staff, seriesId, later);
        String farAway = insertOccurrence(roomId, staff, seriesId, far);

        cancelSeries(staff, seriesId, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.affected").value(2))
                .andExpect(jsonPath("$.data.skipped").value(1));

        statusOf(staff, insideCutoff, "CONFIRMED");
        statusOf(staff, beforeCutoff, "CANCELLED");
        statusOf(staff, farAway, "CANCELLED");
    }

    @Test
    void anAdmin_confirmsEveryPendingOccurrenceAtOnce() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String response = postSeries(staff, daily(roomId, "2030-06-03", "2030-06-05", ""))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String seriesId = JsonPath.read(response, "$.data.series.id");

        confirmSeries(staff, seriesId).andExpect(status().isForbidden());

        confirmSeries(owner, seriesId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.affected").value(3))
                .andExpect(jsonPath("$.data.series.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.series.occurrences[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.series.occurrences[2].status").value("CONFIRMED"));

        // nothing is pending any more
        confirmSeries(owner, seriesId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.affected").value(0));

        cancelSeries(staff, seriesId, null).andExpect(status().isOk());
        confirmSeries(owner, seriesId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A cancelled series cannot be confirmed"));
    }

    @Test
    void movingOneOccurrence_marksItAsAnException() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String response = postSeries(staff, weekly(roomId, "2030-06-03", "2030-06-16", "MONDAY", "WEDNESDAY"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String seriesId = JsonPath.read(response, "$.data.series.id");
        String wednesday = JsonPath.read(response, "$.data.series.occurrences[1].id");

        mockMvc.perform(put("/api/v1/bookings/" + wednesday)
                        .header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roomId":"%s","title":"Moved","startTime":"2030-06-04T11:00:00Z",
                                 "endTime":"2030-06-04T12:00:00Z","attendeeCount":2}
                                """.formatted(roomId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.seriesException").value(true))
                .andExpect(jsonPath("$.data.seriesId").value(seriesId));

        getSeries(staff, seriesId)
                .andExpect(jsonPath("$.data.occurrences[0].seriesException").value(false))
                .andExpect(jsonPath("$.data.occurrences[1].startTime", startsWith("2030-06-04T11:00")))
                .andExpect(jsonPath("$.data.occurrences[1].seriesException").value(true))
                .andExpect(jsonPath("$.data.occurrences[2].seriesException").value(false));
    }

    @Test
    void onlyTheOrganizerAndAdmins_canSeeAndChangeTheSeries() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        TestSession otherStaff = createUserAndLogin(owner, "STAFF");
        TestSession admin = createUserAndLogin(owner, "ADMIN");
        TestSession otherOrg = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String response = postSeries(staff, daily(roomId, "2030-06-03", "2030-06-05", ""))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String seriesId = JsonPath.read(response, "$.data.series.id");

        getSeries(admin, seriesId).andExpect(status().isOk());
        getSeries(otherStaff, seriesId).andExpect(status().isNotFound());
        cancelSeries(otherStaff, seriesId, "mine now").andExpect(status().isNotFound());
        getSeries(otherOrg, seriesId).andExpect(status().isNotFound());
        cancelSeries(otherOrg, seriesId, "hostile").andExpect(status().isNotFound());
        confirmSeries(otherOrg, seriesId).andExpect(status().isNotFound());

        getSeries(staff, seriesId).andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    void equipmentIsReservedForEveryOccurrence_andABadSelectionCreatesNothing() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String projector = createRoomEquipment(owner, roomId, "Projector", 3);

        postSeries(staff, daily(roomId, "2030-06-03", "2030-06-05",
                ",\"equipment\":[{\"equipmentId\":\"" + projector + "\",\"quantity\":2}]"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.series.occurrences[0].equipment[0].quantity").value(2))
                .andExpect(jsonPath("$.data.series.occurrences[2].equipment[0].equipmentName").value("Projector"));

        postSeries(staff, daily(roomId, "2030-06-10", "2030-06-12",
                ",\"equipment\":[{\"equipmentId\":\"" + projector + "\",\"quantity\":99}]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Projector: only 3 available in this room"));

        // the failed request left no bookings behind
        myBookings(staff).andExpect(jsonPath("$.data.totalElements").value(3));
    }

    @Test
    void concurrentSeriesForTheSameSlots_onlyOneSucceeds() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Hot Room", 10);
        String body = weekly(roomId, "2030-06-03", "2030-06-16", "MONDAY", "WEDNESDAY");

        int threads = 3;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return postSeries(staff, body).andReturn().getResponse().getStatus();
            }));
        }
        ready.await();
        go.countDown();

        List<Integer> codes = new ArrayList<>();
        for (Future<Integer> result : results) {
            codes.add(result.get(60, TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertEquals(1, codes.stream().filter(code -> code == 201).count(), "exactly one series wins, got " + codes);
        assertEquals(threads - 1, codes.stream().filter(code -> code == 409).count(),
                "the others get 409, got " + codes);
        myBookings(staff).andExpect(jsonPath("$.data.totalElements").value(4));
    }

    // ---------- helpers ----------

    private String series(String roomId, String frequency, String startDate, String endDate,
                          int interval, String extra) {
        return "{\"roomId\":\"" + roomId + "\",\"title\":\"Weekly sync\",\"purpose\":\"Regular meeting\","
                + "\"startTime\":\"09:00\",\"endTime\":\"10:00\",\"startDate\":\"" + startDate
                + "\",\"endDate\":\"" + endDate + "\",\"frequency\":\"" + frequency
                + "\",\"intervalCount\":" + interval + ",\"attendeeCount\":2" + extra + "}";
    }

    private String daily(String roomId, String startDate, String endDate, String extra) {
        return series(roomId, "DAILY", startDate, endDate, 1, extra);
    }

    private String weekly(String roomId, String startDate, String endDate, String... days) {
        return weeklyWithExtra(roomId, startDate, endDate, "", days);
    }

    private String weeklyWithExtra(String roomId, String startDate, String endDate, String extra, String... days) {
        String list = Arrays.stream(days).map(day -> "\"" + day + "\"").collect(Collectors.joining(","));
        return series(roomId, "WEEKLY", startDate, endDate, 1, ",\"daysOfWeek\":[" + list + "]" + extra);
    }

    private ResultActions postSeries(TestSession actor, String json) throws Exception {
        return mockMvc.perform(post("/api/v1/booking-series")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions getSeries(TestSession actor, String seriesId) throws Exception {
        return mockMvc.perform(get("/api/v1/booking-series/" + seriesId)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    private ResultActions cancelSeries(TestSession actor, String seriesId, String reason) throws Exception {
        var request = post("/api/v1/booking-series/" + seriesId + "/cancel")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()));
        if (reason != null) {
            request.contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"" + reason + "\"}");
        }
        return mockMvc.perform(request);
    }

    private ResultActions confirmSeries(TestSession actor, String seriesId) throws Exception {
        return mockMvc.perform(post("/api/v1/booking-series/" + seriesId + "/confirm")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    private ResultActions myBookings(TestSession actor) throws Exception {
        return mockMvc.perform(get("/api/v1/bookings")
                .param("size", "100")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    private void statusOf(TestSession actor, String bookingId, String expected) throws Exception {
        mockMvc.perform(get("/api/v1/bookings/" + bookingId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())))
                .andExpect(jsonPath("$.data.status").value(expected));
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

    private String insertOccurrence(String roomId, TestSession organizer, String seriesId, Instant start) {
        String bookingId = insertBooking(roomId, organizer.userId(), start, start.plus(Duration.ofHours(1)), "CONFIRMED");
        jdbc.update("update booking set booking_series_id = ? where id = ?",
                UUID.fromString(seriesId), UUID.fromString(bookingId));
        return bookingId;
    }
}