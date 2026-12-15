package com.example.meetingroombooking.booking;

import com.example.meetingroombooking.support.AbstractApiTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BookingListApiTest extends AbstractApiTest {

    @Test
    void myBookings_areListedNewestFirst_withTheirDetails() throws Exception {
        TestSession owner = registerOrganization();
        TestSession alice = createUserAndLogin(owner, "STAFF");
        TestSession bob = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String first = createBooking(alice, roomId, at(9), at(10), 2);
        String second = createBooking(alice, roomId, at(11), at(12), 2);
        createBooking(bob, roomId, at(13), at(14), 2);

        list(alice)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].id").value(second))
                .andExpect(jsonPath("$.data.content[1].id").value(first))
                .andExpect(jsonPath("$.data.content[0].status").value("PENDING"))
                .andExpect(jsonPath("$.data.content[0].userId").value(alice.userId()))
                .andExpect(jsonPath("$.data.content[0].participantCount").value(0))
                .andExpect(jsonPath("$.data.content[0].equipment.length()").value(0));

        // the owner organized nothing, and nobody sees other people's bookings by default
        list(owner).andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void invitedScope_listsTheBookingsISwasInvitedTo() throws Exception {
        TestSession owner = registerOrganization();
        TestSession alice = createUserAndLogin(owner, "STAFF");
        TestSession bob = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(alice, roomId, at(9), at(10), 2);
        createBooking(alice, roomId, at(11), at(12), 2);
        invite(alice, bookingId, bob.userId());

        list(bob, "scope", "INVITED")
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(bookingId))
                .andExpect(jsonPath("$.data.content[0].participantCount").value(1))
                .andExpect(jsonPath("$.data.content[0].myResponse").value("NOT_RESPONDED"));
        list(bob).andExpect(jsonPath("$.data.totalElements").value(0));
        list(alice, "scope", "INVITED").andExpect(jsonPath("$.data.totalElements").value(0));

        mockMvc.perform(put("/api/v1/bookings/" + bookingId + "/participants/me/response")
                        .header(HttpHeaders.AUTHORIZATION, bearer(bob.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"response\":\"ACCEPTED\"}"))
                .andExpect(status().isOk());
        list(bob, "scope", "INVITED").andExpect(jsonPath("$.data.content[0].myResponse").value("ACCEPTED"));
    }

    @Test
    void allScope_isForAdminsOnly_andStaysInsideTheOrganization() throws Exception {
        TestSession owner = registerOrganization();
        TestSession admin = createUserAndLogin(owner, "ADMIN");
        TestSession alice = createUserAndLogin(owner, "STAFF");
        TestSession bob = createUserAndLogin(owner, "STAFF");
        TestSession otherOrg = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        createBooking(alice, roomId, at(9), at(10), 2);
        createBooking(alice, roomId, at(11), at(12), 2);
        createBooking(bob, roomId, at(13), at(14), 2);
        String foreignRoom = createRoom(otherOrg, defaultBranchId(otherOrg), "Foreign Room", 10);
        createBooking(otherOrg, foreignRoom, at(9), at(10), 2);

        list(owner, "scope", "ALL").andExpect(jsonPath("$.data.totalElements").value(3));
        list(admin, "scope", "ALL").andExpect(jsonPath("$.data.totalElements").value(3));
        list(otherOrg, "scope", "ALL").andExpect(jsonPath("$.data.totalElements").value(1));

        list(alice, "scope", "ALL")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        list(owner, "scope", "ALL", "userId", bob.userId())
                .andExpect(jsonPath("$.data.totalElements").value(1));
        list(alice, "userId", bob.userId())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("userId can only be combined with scope=ALL"));
    }

    @Test
    void filtersByStatusRoomAndBranch() throws Exception {
        TestSession owner = registerOrganization();
        TestSession alice = createUserAndLogin(owner, "STAFF");
        String branchId = defaultBranchId(owner);
        String annex = createBranch(owner, "Annex");
        String roomA = createRoom(owner, branchId, "Room A", 10);
        String roomB = createRoom(owner, annex, "Annex Room", 10);
        createBooking(alice, roomA, at(9), at(10), 2);
        String confirmed = createBooking(alice, roomA, at(11), at(12), 2);
        String cancelled = createBooking(alice, roomA, at(13), at(14), 2);
        createBooking(alice, roomB, at(9), at(10), 2);
        confirm(owner, confirmed);
        cancelBooking(alice, cancelled, null).andExpect(status().isOk());

        list(owner, "scope", "ALL", "status", "CONFIRMED").andExpect(jsonPath("$.data.totalElements").value(1));
        list(owner, "scope", "ALL", "status", "CANCELLED").andExpect(jsonPath("$.data.totalElements").value(1));
        mockMvc.perform(get("/api/v1/bookings")
                        .param("scope", "ALL")
                        .param("status", "PENDING", "CONFIRMED")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(jsonPath("$.data.totalElements").value(3));

        list(owner, "scope", "ALL", "roomId", roomA).andExpect(jsonPath("$.data.totalElements").value(3));
        list(owner, "scope", "ALL", "branchId", annex).andExpect(jsonPath("$.data.totalElements").value(1));
        list(owner, "scope", "ALL", "branchId", annex, "status", "CONFIRMED")
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void dateRange_isInclusiveOnBothEnds() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        createBooking(owner, roomId, on(3, 9), on(3, 10), 2);
        createBooking(owner, roomId, on(4, 9), on(4, 10), 2);
        createBooking(owner, roomId, on(5, 9), on(5, 10), 2);

        list(owner, "dateFrom", "2030-06-04").andExpect(jsonPath("$.data.totalElements").value(2));
        list(owner, "dateTo", "2030-06-04").andExpect(jsonPath("$.data.totalElements").value(2));
        list(owner, "dateFrom", "2030-06-04", "dateTo", "2030-06-04")
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].startTime", startsWith("2030-06-04T09:00")));
        list(owner, "dateFrom", "2030-06-03", "dateTo", "2030-06-05")
                .andExpect(jsonPath("$.data.totalElements").value(3));
    }

    @Test
    void dates_areReadInTheOrganizationsTimeZone() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        // 20:00 UTC on the 3rd is 02:30 on the 4th in Yangon (UTC+6:30)
        createBooking(owner, roomId, on(3, 20), on(3, 21), 2);

        list(owner, "dateFrom", "2030-06-03", "dateTo", "2030-06-03")
                .andExpect(jsonPath("$.data.totalElements").value(1));
        list(owner, "dateFrom", "2030-06-04", "dateTo", "2030-06-04")
                .andExpect(jsonPath("$.data.totalElements").value(0));

        mockMvc.perform(put("/api/v1/organization")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"organizationName\":\"Yangon Co\",\"timeZone\":\"Asia/Yangon\"}"))
                .andExpect(status().isOk());

        list(owner, "dateFrom", "2030-06-03", "dateTo", "2030-06-03")
                .andExpect(jsonPath("$.data.totalElements").value(0));
        list(owner, "dateFrom", "2030-06-04", "dateTo", "2030-06-04")
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    void timing_separatesUpcomingFromPastBookings() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        insertBooking(roomId, owner.userId(), hoursFromNow(-3), hoursFromNow(-2), "COMPLETED");
        insertBooking(roomId, owner.userId(), hoursFromNow(-1), hoursFromNow(1), "CONFIRMED");
        createBooking(owner, roomId, at(9), at(10), 2);

        // a booking that is still running counts as upcoming (it has not ended yet)
        list(owner, "timing", "UPCOMING").andExpect(jsonPath("$.data.totalElements").value(2));
        list(owner, "timing", "PAST").andExpect(jsonPath("$.data.totalElements").value(1));
        list(owner).andExpect(jsonPath("$.data.totalElements").value(3));
    }

    @Test
    void search_matchesTitlesAndRoomNames_ignoringCase() throws Exception {
        TestSession owner = registerOrganization();
        String branchId = defaultBranchId(owner);
        String boardroom = createRoom(owner, branchId, "Boardroom Alpha", 10);
        String huddle = createRoom(owner, branchId, "Huddle", 10);
        bookTitled(owner, boardroom, "Budget review", at(9), at(10));
        bookTitled(owner, huddle, "Sprint planning", at(9), at(10));

        list(owner, "q", "BUDGET")
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].title").value("Budget review"));
        list(owner, "q", "huddle")
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].title").value("Sprint planning"));
        list(owner, "q", "zzz").andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void sortingAndPagination() throws Exception {
        TestSession owner = registerOrganization();
        TestSession alice = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        for (int hour = 9; hour <= 13; hour++) {
            createBooking(alice, roomId, at(hour), at(hour + 1), 2);
        }

        list(alice, "size", "2", "page", "1", "sort", "startTime,asc")
                .andExpect(jsonPath("$.data.totalElements").value(5))
                .andExpect(jsonPath("$.data.totalPages").value(3))
                .andExpect(jsonPath("$.data.content.length()").value(2))
                .andExpect(jsonPath("$.data.content[0].startTime", startsWith("2030-06-03T11:00")));
        list(alice, "size", "2", "page", "2", "sort", "startTime,asc")
                .andExpect(jsonPath("$.data.content.length()").value(1));

        list(alice, "sort", "title")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unsupported sort field: title"));
    }

    @Test
    void flags_tellWhatTheCallerMayDo() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String branchId = defaultBranchId(owner);
        Instant soon = Instant.now().plus(Duration.ofMinutes(30));

        String normal = createBooking(staff, createRoom(owner, branchId, "R1", 10), at(9), at(10), 2);
        String soonConfirmed = insertBooking(createRoom(owner, branchId, "R2", 10), staff.userId(),
                soon, soon.plus(Duration.ofHours(1)), "CONFIRMED");
        String running = insertBooking(createRoom(owner, branchId, "R3", 10), staff.userId(),
                hoursFromNow(-1), hoursFromNow(1), "CONFIRMED");
        String ended = insertBooking(createRoom(owner, branchId, "R4", 10), staff.userId(),
                hoursFromNow(-3), hoursFromNow(-2), "CONFIRMED");
        String cancelled = insertBooking(createRoom(owner, branchId, "R5", 10), staff.userId(),
                hoursFromNow(48), hoursFromNow(49), "CANCELLED");
        String soonPending = insertBooking(createRoom(owner, branchId, "R6", 10), staff.userId(),
                soon, soon.plus(Duration.ofHours(1)), "PENDING");

        // order: canCancel, canReschedule, canEdit, canApprove
        assertEquals("TTTF", flags(staff, "MINE", normal));
        assertEquals("TTTT", flags(owner, "ALL", normal));

        assertEquals("FFTF", flags(staff, "MINE", soonConfirmed));   // inside the cutoff
        assertEquals("TTTF", flags(owner, "ALL", soonConfirmed));    // admins ignore the cutoff

        assertEquals("FFTF", flags(staff, "MINE", running));
        assertEquals("TFTF", flags(owner, "ALL", running));          // already started: cancel only

        assertEquals("FFFF", flags(staff, "MINE", ended));
        assertEquals("FFFF", flags(owner, "ALL", ended));
        assertEquals("FFFF", flags(staff, "MINE", cancelled));
        assertEquals("FFFF", flags(owner, "ALL", cancelled));

        assertEquals("FFTF", flags(staff, "MINE", soonPending));
        assertEquals("TTTT", flags(owner, "ALL", soonPending));
    }

    @Test
    void listAndDetail_carryParticipantsAndEquipment() throws Exception {
        TestSession owner = registerOrganization();
        TestSession alice = createUserAndLogin(owner, "STAFF");
        TestSession bob = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String projector = createRoomEquipment(owner, roomId, "Projector", 3);
        String bookingId = createBooking(alice, roomId, at(9), at(10), 2);
        invite(alice, bookingId, bob.userId());
        mockMvc.perform(put("/api/v1/bookings/" + bookingId + "/equipments")
                        .header(HttpHeaders.AUTHORIZATION, bearer(alice.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"equipment\":[{\"equipmentId\":\"" + projector + "\",\"quantity\":2}]}"))
                .andExpect(status().isOk());

        list(alice)
                .andExpect(jsonPath("$.data.content[0].participantCount").value(1))
                .andExpect(jsonPath("$.data.content[0].equipment.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].equipment[0].equipmentName").value("Projector"))
                .andExpect(jsonPath("$.data.content[0].equipment[0].quantity").value(2))
                .andExpect(jsonPath("$.data.content[0].myResponse").isEmpty());

        mockMvc.perform(get("/api/v1/bookings/" + bookingId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(bob.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.participantCount").value(1))
                .andExpect(jsonPath("$.data.equipment[0].quantity").value(2))
                .andExpect(jsonPath("$.data.myResponse").value("NOT_RESPONDED"))
                .andExpect(jsonPath("$.data.canCancel").value(false))
                .andExpect(jsonPath("$.data.canEdit").value(false));
    }

    @Test
    void commandResponses_carryTheUpdatedFlags() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, at(9), at(10), 2);

        mockMvc.perform(post("/api/v1/bookings/" + bookingId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.canApprove").value(false))
                .andExpect(jsonPath("$.data.canCancel").value(true));

        cancelBooking(staff, bookingId, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.canCancel").value(false))
                .andExpect(jsonPath("$.data.canReschedule").value(false))
                .andExpect(jsonPath("$.data.canEdit").value(false));
    }

    @Test
    void invalidParameters_return400() throws Exception {
        TestSession owner = registerOrganization();

        list(owner, "scope", "EVERYTHING").andExpect(status().isBadRequest());
        list(owner, "status", "MAYBE").andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        list(owner, "dateFrom", "tomorrow").andExpect(status().isBadRequest());
        list(owner, "dateFrom", "2030-06-05", "dateTo", "2030-06-04")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("dateFrom must not be after dateTo"));
        mockMvc.perform(get("/api/v1/bookings"))
                .andExpect(status().isUnauthorized());
    }

    // 2030-06-03 is a Monday
    private static String at(int hour) {
        return on(3, hour);
    }

    private static String on(int day, int hour) {
        return "2030-06-%02dT%02d:00:00Z".formatted(day, hour);
    }

    private ResultActions list(TestSession actor, String... params) throws Exception {
        var request = get("/api/v1/bookings").header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()));
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request);
    }

    private String flags(TestSession actor, String scope, String bookingId) throws Exception {
        String json = list(actor, "scope", scope, "size", "100").andReturn().getResponse().getContentAsString();
        StringBuilder result = new StringBuilder();
        for (String name : List.of("canCancel", "canReschedule", "canEdit", "canApprove")) {
            List<Boolean> values = JsonPath.read(json, "$.data.content[?(@.id == '" + bookingId + "')]." + name);
            result.append(values.get(0) ? 'T' : 'F');
        }
        return result.toString();
    }

    private String bookTitled(TestSession actor, String roomId, String title, String start, String end)
            throws Exception {
        String body = """
                {"roomId":"%s","title":"%s","startTime":"%s","endTime":"%s","attendeeCount":2}
                """.formatted(roomId, title, start, end);
        String response = mockMvc.perform(post("/api/v1/bookings")
                        .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data.id");
    }

    private void invite(TestSession organizer, String bookingId, String userId) throws Exception {
        mockMvc.perform(post("/api/v1/bookings/" + bookingId + "/participants")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\":[\"" + userId + "\"]}"))
                .andExpect(status().isCreated());
    }

    private void confirm(TestSession admin, String bookingId) throws Exception {
        mockMvc.perform(post("/api/v1/bookings/" + bookingId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.accessToken())))
                .andExpect(status().isOk());
    }
}