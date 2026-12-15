package com.example.meetingroombooking.booking;

import com.example.meetingroombooking.support.AbstractApiTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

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
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BookingParticipantApiTest extends AbstractApiTest {

    @Test
    void organizer_invitesUsersAndGuests_andGuestEmailsStayPrivate() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        String bookingId = newBooking(owner, organizer, 10);

        add(organizer, bookingId, "{\"userIds\":[\"" + colleague.userId() + "\"],"
                + "\"guests\":[{\"name\":\"Visitor\",\"email\":\"Visitor@Client.com\"}]}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].guest").value(false))
                .andExpect(jsonPath("$.data[0].userId").value(colleague.userId()))
                .andExpect(jsonPath("$.data[0].responseStatus").value("NOT_RESPONDED"))
                .andExpect(jsonPath("$.data[1].guest").value(true))
                .andExpect(jsonPath("$.data[1].name").value("Visitor"))
                .andExpect(jsonPath("$.data[1].email").value("visitor@client.com"));

        list(organizer, bookingId)
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[?(@.email == 'visitor@client.com')]").isNotEmpty());

        // an invited colleague sees who is coming, but not the guest's email address
        list(colleague, bookingId)
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[?(@.name == 'Visitor')]").isNotEmpty())
                .andExpect(jsonPath("$.data[?(@.email == 'visitor@client.com')]").isEmpty());
    }

    @Test
    void invitedUser_canSeeTheBooking_butAStrangerCannot() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        TestSession stranger = createUserAndLogin(owner, "STAFF");
        String bookingId = newBooking(owner, organizer, 10);
        add(organizer, bookingId, users(colleague.userId())).andExpect(status().isCreated());

        getBooking(colleague, bookingId).andExpect(status().isOk());
        getBooking(stranger, bookingId).andExpect(status().isNotFound());
        list(stranger, bookingId).andExpect(status().isNotFound());
        // the status history stays private to the organizer and admins
        mockMvc.perform(get("/api/v1/bookings/" + bookingId + "/history")
                        .header(HttpHeaders.AUTHORIZATION, bearer(colleague.accessToken())))
                .andExpect(status().isNotFound());
    }

    @Test
    void invitedUser_acceptsAndDeclines_andOthersCannotAnswer() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        String bookingId = newBooking(owner, organizer, 10);
        add(organizer, bookingId, users(colleague.userId())).andExpect(status().isCreated());

        respond(colleague, bookingId, "ACCEPTED")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.responseStatus").value("ACCEPTED"));
        assertEquals("ACCEPTED", responseOf(organizer, bookingId, colleague.userId()));

        respond(colleague, bookingId, "DECLINED")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.responseStatus").value("DECLINED"));
        assertEquals("DECLINED", responseOf(organizer, bookingId, colleague.userId()));

        respond(colleague, bookingId, "NOT_RESPONDED").andExpect(status().isBadRequest());
        respond(colleague, bookingId, "MAYBE").andExpect(status().isBadRequest());
        mockMvc.perform(put(path(bookingId) + "/me/response")
                        .header(HttpHeaders.AUTHORIZATION, bearer(colleague.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        // the organizer was not invited, so there is nothing for them to answer
        respond(organizer, bookingId, "ACCEPTED").andExpect(status().isNotFound());
    }

    @Test
    void invalidInvitations_areRejected() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        String bookingId = newBooking(owner, organizer, 10);

        add(organizer, bookingId, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invite at least one user or guest"));

        add(organizer, bookingId, users(colleague.userId(), colleague.userId()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("userIds contains duplicates"));

        add(organizer, bookingId, users(organizer.userId()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The organizer of a booking does not need to be invited"));

        add(organizer, bookingId, "{\"guests\":[{\"name\":\"A\",\"email\":\"a@x.com\"},"
                + "{\"name\":\"B\",\"email\":\"A@X.com\"}]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("guests contains duplicate email addresses"));

        add(organizer, bookingId, "{\"guests\":[{\"name\":\"\",\"email\":\"not-an-email\"}]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(2));

        String tooMany = IntStream.range(0, 21)
                .mapToObj(i -> "\"" + UUID.randomUUID() + "\"")
                .collect(Collectors.joining(","));
        add(organizer, bookingId, "{\"userIds\":[" + tooMany + "]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        list(organizer, bookingId).andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void onlyActiveUsersOfTheSameOrganization_canBeInvited() throws Exception {
        TestSession owner = registerOrganization();
        TestSession otherOrg = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        TestSession leaver = createUserAndLogin(owner, "STAFF");
        String bookingId = newBooking(owner, organizer, 10);

        mockMvc.perform(patch("/api/v1/users/" + leaver.userId() + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isOk());

        add(organizer, bookingId, users(otherOrg.userId())).andExpect(status().isNotFound());
        add(organizer, bookingId, users(leaver.userId())).andExpect(status().isNotFound());
        add(organizer, bookingId, users(UUID.randomUUID().toString())).andExpect(status().isNotFound());
        list(organizer, bookingId).andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void invitingTheSamePersonTwice_isRejected() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        String bookingId = newBooking(owner, organizer, 10);

        add(organizer, bookingId, users(colleague.userId())).andExpect(status().isCreated());
        add(organizer, bookingId, users(colleague.userId()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_RESOURCE"));

        add(organizer, bookingId, guest("Visitor", "visitor@client.com")).andExpect(status().isCreated());
        add(organizer, bookingId, guest("Visitor Again", "VISITOR@client.com"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_RESOURCE"));
    }

    @Test
    void invitations_cannotExceedTheRoomCapacity() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        TestSession a = createUserAndLogin(owner, "STAFF");
        TestSession b = createUserAndLogin(owner, "STAFF");
        TestSession c = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Tiny Room", 3);
        String bookingId = createBooking(organizer, roomId, at(9), at(10), 2);

        // the organizer plus two invitees fill the room
        add(organizer, bookingId, users(a.userId(), b.userId())).andExpect(status().isCreated());
        add(organizer, bookingId, users(c.userId()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The room holds at most 3 people, including the organizer"));

        remove(organizer, bookingId, participantIdOf(organizer, bookingId, a.userId()))
                .andExpect(status().isOk());
        add(organizer, bookingId, users(c.userId())).andExpect(status().isCreated());
    }

    @Test
    void onlyTheOrganizerAndAdminsCanManageParticipants() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        TestSession stranger = createUserAndLogin(owner, "STAFF");
        TestSession admin = createUserAndLogin(owner, "ADMIN");
        String bookingId = newBooking(owner, organizer, 10);
        add(organizer, bookingId, users(colleague.userId())).andExpect(status().isCreated());
        String colleagueParticipant = participantIdOf(organizer, bookingId, colleague.userId());

        // an invitee cannot invite or remove anybody
        add(colleague, bookingId, guest("Friend", "friend@x.com")).andExpect(status().isNotFound());
        remove(colleague, bookingId, colleagueParticipant).andExpect(status().isNotFound());
        add(stranger, bookingId, guest("Friend", "friend@x.com")).andExpect(status().isNotFound());

        add(admin, bookingId, guest("Client A", "a@client.com")).andExpect(status().isCreated());
        add(owner, bookingId, guest("Client B", "b@client.com")).andExpect(status().isCreated());
        list(organizer, bookingId).andExpect(jsonPath("$.data.length()").value(3));
    }

    @Test
    void removeParticipant_works_andUnknownIdsAreNotFound() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        String bookingId = newBooking(owner, organizer, 10);
        add(organizer, bookingId, users(colleague.userId())).andExpect(status().isCreated());
        String participantId = participantIdOf(organizer, bookingId, colleague.userId());

        remove(organizer, bookingId, participantId).andExpect(status().isOk());
        list(organizer, bookingId).andExpect(jsonPath("$.data.length()").value(0));
        remove(organizer, bookingId, participantId).andExpect(status().isNotFound());
        remove(organizer, bookingId, UUID.randomUUID().toString()).andExpect(status().isNotFound());

        // the removed colleague no longer sees the booking
        getBooking(colleague, bookingId).andExpect(status().isNotFound());
    }

    @Test
    void cancelledOrEndedBookings_cannotChangeParticipants() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(organizer, roomId, at(9), at(10), 2);
        add(organizer, bookingId, users(colleague.userId())).andExpect(status().isCreated());
        String participantId = participantIdOf(organizer, bookingId, colleague.userId());

        cancelBooking(organizer, bookingId, null).andExpect(status().isOk());

        add(organizer, bookingId, guest("Late Guest", "late@x.com"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_BOOKING_STATE"))
                .andExpect(jsonPath("$.message").value(
                        "Participants can only be changed on pending or confirmed bookings (current status: CANCELLED)"));
        remove(organizer, bookingId, participantId).andExpect(status().isConflict());
        respond(colleague, bookingId, "ACCEPTED").andExpect(status().isConflict());
        // the record is kept
        list(organizer, bookingId).andExpect(jsonPath("$.data.length()").value(1));

        String ended = insertBooking(roomId, organizer.userId(), hoursFromNow(-3), hoursFromNow(-2), "CONFIRMED");
        add(organizer, ended, guest("Too Late", "toolate@x.com"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The booking has already ended"));
    }

    @Test
    void movingTheBooking_resetsTheAnswers_butEditingTextDoesNot() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(organizer, roomId, at(9), at(10), 2);
        add(organizer, bookingId, users(colleague.userId())).andExpect(status().isCreated());
        respond(colleague, bookingId, "ACCEPTED").andExpect(status().isOk());

        // only the title changes: the answer stays
        mockMvc.perform(put("/api/v1/bookings/" + bookingId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(moveJson(roomId, "Renamed meeting", at(9), at(10))))
                .andExpect(status().isOk());
        assertEquals("ACCEPTED", responseOf(organizer, bookingId, colleague.userId()));

        // the time changes: everybody has to answer again
        mockMvc.perform(put("/api/v1/bookings/" + bookingId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(moveJson(roomId, "Renamed meeting", at(11), at(12))))
                .andExpect(status().isOk());
        assertEquals("NOT_RESPONDED", responseOf(organizer, bookingId, colleague.userId()));
    }

    @Test
    void concurrentInvitations_neverExceedTheCapacity() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Tiny Room", 3);
        String bookingId = createBooking(organizer, roomId, at(9), at(10), 2);

        // room for exactly two more people next to the organizer
        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            String body = guest("Guest " + i, "guest" + i + "@client.com");
            results.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return add(organizer, bookingId, body).andReturn().getResponse().getStatus();
            }));
        }
        ready.await();
        go.countDown();

        List<Integer> codes = new ArrayList<>();
        for (Future<Integer> result : results) {
            codes.add(result.get(60, TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertEquals(2, codes.stream().filter(code -> code == 201).count(), "two invitations fit, got " + codes);
        assertEquals(2, codes.stream().filter(code -> code == 400).count(), "the rest are refused, got " + codes);
        list(organizer, bookingId).andExpect(jsonPath("$.data.length()").value(2));
    }

    @Test
    void anotherOrganization_cannotTouchTheParticipants() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        TestSession otherOrg = registerOrganization();
        String bookingId = newBooking(owner, organizer, 10);
        add(organizer, bookingId, users(colleague.userId())).andExpect(status().isCreated());
        String participantId = participantIdOf(organizer, bookingId, colleague.userId());

        list(otherOrg, bookingId).andExpect(status().isNotFound());
        add(otherOrg, bookingId, guest("Spy", "spy@x.com")).andExpect(status().isNotFound());
        remove(otherOrg, bookingId, participantId).andExpect(status().isNotFound());
        respond(otherOrg, bookingId, "ACCEPTED").andExpect(status().isNotFound());

        list(organizer, bookingId).andExpect(jsonPath("$.data.length()").value(1));
    }

    // 2030-06-03 is a Monday
    private static String at(int hour) {
        return "2030-06-03T%02d:00:00Z".formatted(hour);
    }

    private String newBooking(TestSession owner, TestSession organizer, int capacity) throws Exception {
        String roomId = createRoom(owner, defaultBranchId(owner), "Room " + shortId(), capacity);
        return createBooking(organizer, roomId, at(9), at(10), 2);
    }

    private static String users(String... userIds) {
        return "{\"userIds\":[" + Arrays.stream(userIds).map(id -> "\"" + id + "\"")
                .collect(Collectors.joining(",")) + "]}";
    }

    private static String guest(String name, String email) {
        return "{\"guests\":[{\"name\":\"" + name + "\",\"email\":\"" + email + "\"}]}";
    }

    private String moveJson(String roomId, String title, String start, String end) {
        return """
                {"roomId":"%s","title":"%s","purpose":"Updated",
                 "startTime":"%s","endTime":"%s","attendeeCount":2}
                """.formatted(roomId, title, start, end);
    }

    private String path(String bookingId) {
        return "/api/v1/bookings/" + bookingId + "/participants";
    }

    private ResultActions add(TestSession actor, String bookingId, String json) throws Exception {
        return mockMvc.perform(post(path(bookingId))
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions list(TestSession actor, String bookingId) throws Exception {
        return mockMvc.perform(get(path(bookingId))
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    private ResultActions remove(TestSession actor, String bookingId, String participantId) throws Exception {
        return mockMvc.perform(delete(path(bookingId) + "/" + participantId)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    private ResultActions respond(TestSession actor, String bookingId, String response) throws Exception {
        return mockMvc.perform(put(path(bookingId) + "/me/response")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"response\":\"" + response + "\"}"));
    }

    private ResultActions getBooking(TestSession actor, String bookingId) throws Exception {
        return mockMvc.perform(get("/api/v1/bookings/" + bookingId)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    private String participantIdOf(TestSession actor, String bookingId, String userId) throws Exception {
        String json = list(actor, bookingId).andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(json, "$.data[?(@.userId == '" + userId + "')].id");
        return ids.get(0);
    }

    private String responseOf(TestSession actor, String bookingId, String userId) throws Exception {
        String json = list(actor, bookingId).andReturn().getResponse().getContentAsString();
        List<String> statuses = JsonPath.read(json, "$.data[?(@.userId == '" + userId + "')].responseStatus");
        return statuses.get(0);
    }
}