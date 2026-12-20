package com.example.meetingroombooking.booking;

import com.example.meetingroombooking.booking.rsvp.RsvpTokenService;
import com.example.meetingroombooking.notification.email.EmailDispatchService;
import com.example.meetingroombooking.notification.email.EmailMessage;
import com.example.meetingroombooking.support.AbstractApiTest;
import com.example.meetingroombooking.support.FakeEmailSender;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RsvpApiTest extends AbstractApiTest {

    private static final Pattern LINK = Pattern.compile("http://localhost:5173/rsvp/(\\S+)");

    @Autowired
    private EmailDispatchService dispatcher;
    @Autowired
    private FakeEmailSender fakeEmail;
    @Autowired
    private RsvpTokenService tokens;

    @BeforeEach
    void emptyTheOutbox() {
        fakeEmail.reset();
        jdbc.update("delete from notifications where channel = 'EMAIL'");
    }

    @Test
    void theInvitationEmail_carriesALinkThatOpensWithoutLoggingIn() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(organizer, roomId, at(9), at(10), 2);
        inviteGuest(organizer, bookingId, "Visitor", "visitor@client.com");
        dispatcher.dispatchPending(50);

        EmailMessage invitation = fakeEmail.sentTo("visitor@client.com").get(0);
        Matcher matcher = LINK.matcher(invitation.text());
        assertTrue(matcher.find(), "the email must contain the link");
        String token = matcher.group(1);
        assertTrue(invitation.html().contains("/rsvp/" + token));
        assertTrue(invitation.text().contains("Respond to the invitation"));

        view(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.guestName").value("Visitor"))
                .andExpect(jsonPath("$.data.title").value("Team sync"))
                .andExpect(jsonPath("$.data.roomName").value("Room A"))
                .andExpect(jsonPath("$.data.branchName").value("Head Office"))
                .andExpect(jsonPath("$.data.organizerName").value("User " + organizer.email()))
                .andExpect(jsonPath("$.data.timeZone").value("UTC"))
                .andExpect(jsonPath("$.data.response").value("NOT_RESPONDED"))
                .andExpect(jsonPath("$.data.bookingStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.canRespond").value(true))
                // the guest is told nothing more than they need
                .andExpect(jsonPath("$.data.purpose").doesNotExist())
                .andExpect(jsonPath("$.data.participants").doesNotExist())
                .andExpect(jsonPath("$.data.id").doesNotExist());

        // a leftover or bogus Authorization header must not break a public endpoint
        mockMvc.perform(get("/api/v1/rsvp/" + token).header(HttpHeaders.AUTHORIZATION, "Bearer not-a-real-token"))
                .andExpect(status().isOk());
    }

    @Test
    void aGuestAnswersAndChangesTheirMind_andTheOrganizerHearsAboutEveryChange() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(organizer, roomId, at(9), at(10), 2);
        String token = tokenOf(inviteGuest(organizer, bookingId, "Visitor", "visitor@client.com"));

        respond(token, "ACCEPTED")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.response").value("ACCEPTED"));
        // the same answer again changes nothing and tells nobody
        respond(token, "ACCEPTED").andExpect(status().isOk());
        respond(token, "DECLINED")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.response").value("DECLINED"));

        mockMvc.perform(get("/api/v1/bookings/" + bookingId + "/participants")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer.accessToken())))
                .andExpect(jsonPath("$.data[0].responseStatus").value("DECLINED"));

        mockMvc.perform(get("/api/v1/notifications")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer.accessToken())))
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].type").value("PARTICIPANT_RESPONDED"))
                .andExpect(jsonPath("$.data.content[0].title").value("Invitation declined"))
                .andExpect(jsonPath("$.data.content[0].message", containsString("Visitor declined your invitation")))
                .andExpect(jsonPath("$.data.content[1].title").value("Invitation accepted"));
        // and by email
        assertEquals(2, jdbc.queryForObject("select count(*) from notifications where channel = 'EMAIL' "
                        + "and notification_type = 'PARTICIPANT_RESPONDED' and recipient_email = ?",
                Integer.class, organizer.email()));
    }

    @Test
    void aColleagueWhoAnswers_isAlsoReportedToTheOrganizer() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(organizer, roomId, at(9), at(10), 2);
        mockMvc.perform(post("/api/v1/bookings/" + bookingId + "/participants")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\":[\"" + colleague.userId() + "\"]}"))
                .andExpect(status().isCreated());

        mockMvc.perform(put("/api/v1/bookings/" + bookingId + "/participants/me/response")
                        .header(HttpHeaders.AUTHORIZATION, bearer(colleague.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"response\":\"ACCEPTED\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/notifications")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer.accessToken())))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].title").value("Invitation accepted"))
                .andExpect(jsonPath("$.data.content[0].message", containsString("User " + colleague.email())));
    }

    @Test
    void invalidAnswersAreRefused() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(organizer, roomId, at(9), at(10), 2);
        String token = tokenOf(inviteGuest(organizer, bookingId, "Visitor", "visitor@client.com"));

        respond(token, "NOT_RESPONDED")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("response must be ACCEPTED or DECLINED"));
        respond(token, "MAYBE").andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/v1/rsvp/" + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        view(token).andExpect(jsonPath("$.data.response").value("NOT_RESPONDED"));
    }

    @Test
    void forgedExpiredOrForeignLinks_allLookLikeNothing() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(organizer, roomId, at(9), at(10), 2);
        String guestA = inviteGuest(organizer, bookingId, "Guest A", "a@client.com");
        String guestB = inviteGuest(organizer, bookingId, "Guest B", "b@client.com");
        String tokenA = tokenOf(guestA);
        String tokenB = tokenOf(guestB);
        mockMvc.perform(post("/api/v1/bookings/" + bookingId + "/participants")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\":[\"" + colleague.userId() + "\"]}"))
                .andExpect(status().isCreated());
        String colleagueParticipant = JsonPath.<List<String>>read(
                mockMvc.perform(get("/api/v1/bookings/" + bookingId + "/participants")
                                .header(HttpHeaders.AUTHORIZATION, bearer(organizer.accessToken())))
                        .andReturn().getResponse().getContentAsString(),
                "$.data[?(@.userId == '" + colleague.userId() + "')].id").get(0);

        List<String> bad = List.of(
                "not-a-token",
                tokenA.substring(0, tokenA.length() - 1) + (tokenA.endsWith("A") ? "B" : "A"),
                guestB + tokenA.substring(36),                       // B's id with A's signature
                UUID.randomUUID() + "." + tokenA.substring(37),
                tokenA.toUpperCase(),
                tokenA + "x".repeat(300),
                // correctly signed, but for a colleague with an account: this link is only for outside guests
                tokens.create(UUID.fromString(colleagueParticipant)));
        for (String token : bad) {
            view(token)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
                    .andExpect(jsonPath("$.message").value("Invitation not found or expired"));
            respond(token, "ACCEPTED").andExpect(status().isNotFound());
        }
        // nobody's answer changed
        view(tokenA).andExpect(jsonPath("$.data.response").value("NOT_RESPONDED"));
        view(tokenB).andExpect(jsonPath("$.data.response").value("NOT_RESPONDED"));
    }

    @Test
    void aCancelledBooking_canBeSeenButNotAnswered_andAnEndedOneIsGone() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(organizer, roomId, at(9), at(10), 2);
        String token = tokenOf(inviteGuest(organizer, bookingId, "Visitor", "visitor@client.com"));

        cancelBooking(organizer, bookingId, "Plans changed").andExpect(status().isOk());

        view(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bookingStatus").value("CANCELLED"))
                .andExpect(jsonPath("$.data.canRespond").value(false));
        respond(token, "ACCEPTED")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_BOOKING_STATE"));

        // once the booking is over the link stops working altogether
        String ended = insertBooking(roomId, organizer.userId(), hoursFromNow(-3), hoursFromNow(-2), "CONFIRMED");
        UUID participantId = UUID.randomUUID();
        jdbc.update("insert into booking_participants (id, booking_id, guest_name, guest_email) values (?, ?, ?, ?)",
                participantId, UUID.fromString(ended), "Late Guest", "late@client.com");
        String endedToken = tokens.create(participantId);
        view(endedToken).andExpect(status().isNotFound());
        respond(endedToken, "ACCEPTED").andExpect(status().isNotFound());
    }

    @Test
    void movingTheBooking_clearsTheAnswer_andTheNewEmailCarriesTheSameLink() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(organizer, roomId, at(9), at(10), 2);
        String token = tokenOf(inviteGuest(organizer, bookingId, "Visitor", "visitor@client.com"));
        respond(token, "ACCEPTED").andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/bookings/" + bookingId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roomId\":\"" + roomId + "\",\"title\":\"Team sync\",\"startTime\":\""
                                + at(11) + "\",\"endTime\":\"" + at(12) + "\",\"attendeeCount\":2}"))
                .andExpect(status().isOk());

        view(token).andExpect(jsonPath("$.data.response").value("NOT_RESPONDED"));
        dispatcher.dispatchPending(50);
        List<EmailMessage> mails = fakeEmail.sentTo("visitor@client.com");
        EmailMessage update = mails.get(mails.size() - 1);
        assertEquals("Booking updated", update.subject());
        assertTrue(update.text().contains("Please respond again."));
        assertTrue(update.text().contains("/rsvp/" + token));
    }

    @Test
    void aGuestWhoWasRemoved_losesTheLink_andACancellationEmailHasNone() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(organizer, roomId, at(9), at(10), 2);
        String participantId = inviteGuest(organizer, bookingId, "Visitor", "visitor@client.com");
        String token = tokenOf(participantId);
        view(token).andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/bookings/" + bookingId + "/participants/" + participantId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer.accessToken())))
                .andExpect(status().isOk());
        view(token).andExpect(status().isNotFound());
        respond(token, "ACCEPTED").andExpect(status().isNotFound());

        // a guest who stays gets the cancellation without a link, because there is nothing left to answer
        String otherBooking = createBooking(organizer, roomId, at(13), at(14), 2);
        inviteGuest(organizer, otherBooking, "Other", "other@client.com");
        cancelBooking(organizer, otherBooking, null).andExpect(status().isOk());
        dispatcher.dispatchPending(50);
        List<EmailMessage> mails = fakeEmail.sentTo("other@client.com");
        EmailMessage cancelled = mails.get(mails.size() - 1);
        assertEquals("Booking cancelled", cancelled.subject());
        assertTrue(!cancelled.text().contains("/rsvp/"));
    }

    // ---------- helpers ----------

    // 2030-06-03 is a Monday
    private static String at(int hour) {
        return "2030-06-03T%02d:00:00Z".formatted(hour);
    }

    /** @return the id of the new participant */
    private String inviteGuest(TestSession organizer, String bookingId, String name, String email) throws Exception {
        String response = mockMvc.perform(post("/api/v1/bookings/" + bookingId + "/participants")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"guests\":[{\"name\":\"" + name + "\",\"email\":\"" + email + "\"}]}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data[0].id");
    }

    private String tokenOf(String participantId) {
        return tokens.create(UUID.fromString(participantId));
    }

    // no Authorization header: these endpoints are public
    private ResultActions view(String token) throws Exception {
        return mockMvc.perform(get("/api/v1/rsvp/" + token));
    }

    private ResultActions respond(String token, String response) throws Exception {
        return mockMvc.perform(put("/api/v1/rsvp/" + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"response\":\"" + response + "\"}"));
    }
}