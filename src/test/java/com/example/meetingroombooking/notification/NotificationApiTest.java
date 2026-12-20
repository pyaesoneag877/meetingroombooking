package com.example.meetingroombooking.notification;

import com.example.meetingroombooking.booking.service.BookingMaintenanceService;
import com.example.meetingroombooking.common.job.HousekeepingService;
import com.example.meetingroombooking.support.AbstractApiTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NotificationApiTest extends AbstractApiTest {

    @Autowired
    private BookingMaintenanceService maintenance;
    @Autowired
    private HousekeepingService housekeeping;

    @Test
    void aPendingBooking_notifiesTheAdmins_butNotTheOrganizer() throws Exception {
        TestSession owner = registerOrganization();
        TestSession admin = createUserAndLogin(owner, "ADMIN");
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);

        createBooking(staff, roomId, at(9), at(10), 2);

        for (TestSession recipient : List.of(owner, admin)) {
            notifications(recipient)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.totalElements").value(1))
                    .andExpect(jsonPath("$.data.content[0].type").value("BOOKING_CREATED"))
                    .andExpect(jsonPath("$.data.content[0].title").value("Booking awaiting approval"))
                    .andExpect(jsonPath("$.data.content[0].message", containsString("Room A")))
                    .andExpect(jsonPath("$.data.content[0].message", containsString("Team sync")))
                    .andExpect(jsonPath("$.data.content[0].message", containsString("(UTC)")))
                    .andExpect(jsonPath("$.data.content[0].read").value(false))
                    .andExpect(jsonPath("$.data.content[0].bookingId").isNotEmpty());
        }
        assertEquals(0, unread(staff));

        // an admin books without needing approval, so nobody has to be told
        createBooking(admin, roomId, at(11), at(12), 2);
        assertEquals(1, unread(owner));
        assertEquals(1, unread(admin));
    }

    @Test
    void confirming_tellsTheOrganizer_butNotTheAdminWhoDidIt() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, at(9), at(10), 2);

        action(owner, bookingId, "confirm").andExpect(status().isOk());

        notifications(staff)
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].type").value("BOOKING_CONFIRMED"))
                .andExpect(jsonPath("$.data.content[0].title").value("Booking confirmed"))
                .andExpect(jsonPath("$.data.content[0].message", containsString("Team sync")));
        assertEquals(1, unread(owner)); // only the original request
    }

    @Test
    void rejecting_tellsTheOrganizerAndTheInvitedPeople_withTheReason() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, at(9), at(10), 2);
        invite(staff, bookingId, colleague.userId());

        mockMvc.perform(post("/api/v1/bookings/" + bookingId + "/reject")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Room is reserved for the board\"}"))
                .andExpect(status().isOk());

        notifications(staff)
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].type").value("BOOKING_CANCELLED"))
                .andExpect(jsonPath("$.data.content[0].title").value("Booking rejected"))
                .andExpect(jsonPath("$.data.content[0].message", containsString("Room is reserved for the board")));

        notifications(colleague)
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[?(@.type == 'PARTICIPANT_INVITED')]").isNotEmpty())
                .andExpect(jsonPath("$.data.content[?(@.type == 'BOOKING_CANCELLED')]").isNotEmpty());
    }

    @Test
    void anOrganizerWhoCancels_tellsTheInvitedPeople_butNobodyElse() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, at(9), at(10), 2);
        invite(staff, bookingId, colleague.userId());

        cancelBooking(staff, bookingId, "Plans changed").andExpect(status().isOk());

        notifications(colleague)
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].type").value("BOOKING_CANCELLED"))
                .andExpect(jsonPath("$.data.content[0].message", containsString("Plans changed")));
        assertEquals(0, unread(staff));
        assertEquals(1, unread(owner)); // only the original request
    }

    @Test
    void rescheduling_tellsTheRightPeople() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, at(9), at(10), 2);
        invite(staff, bookingId, colleague.userId());
        action(owner, bookingId, "confirm").andExpect(status().isOk());
        assertEquals(1, unread(staff));
        assertEquals(1, unread(colleague));
        assertEquals(1, unread(owner));

        // the organizer moves a confirmed booking: it needs approval again
        move(staff, bookingId, moveJson(roomId, at(11), at(12))).andExpect(status().isOk());

        notifications(colleague)
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].type").value("BOOKING_UPDATED"))
                .andExpect(jsonPath("$.data.content[0].title").value("Booking updated"))
                .andExpect(jsonPath("$.data.content[0].message", containsString("Please respond again")));
        notifications(owner)
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].title").value("Booking awaiting approval again"));
        assertEquals(1, unread(staff)); // they did it themselves

        // an admin moves it: the organizer and the invited people hear about it, the admin does not
        move(owner, bookingId, moveJson(roomId, at(13), at(14))).andExpect(status().isOk());

        notifications(staff)
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].title").value("Booking rescheduled"));
        assertEquals(3, unread(colleague));
        assertEquals(2, unread(owner));
    }

    @Test
    void invitingPeople_notifiesOnlyTheInvitedUsers() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = createBooking(staff, roomId, at(9), at(10), 2);

        mockMvc.perform(post("/api/v1/bookings/" + bookingId + "/participants")
                        .header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\":[\"" + colleague.userId() + "\"],"
                                + "\"guests\":[{\"name\":\"Visitor\",\"email\":\"visitor@client.com\"}]}"))
                .andExpect(status().isCreated());

        notifications(colleague)
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].type").value("PARTICIPANT_INVITED"))
                .andExpect(jsonPath("$.data.content[0].title").value("You were invited to a booking"))
                .andExpect(jsonPath("$.data.content[0].message", containsString("Team sync")));
        assertEquals(0, unread(staff));
        assertEquals(1, unread(owner)); // only the original request
    }

    @Test
    void aSeries_notifiesOncePerSeries_notOncePerOccurrence() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);

        String response = mockMvc.perform(post("/api/v1/booking-series")
                        .header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roomId\":\"" + roomId + "\",\"title\":\"Standup\",\"startTime\":\"09:00\","
                                + "\"endTime\":\"09:30\",\"startDate\":\"2030-06-03\",\"endDate\":\"2030-06-05\","
                                + "\"frequency\":\"DAILY\",\"attendeeCount\":2}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String seriesId = JsonPath.read(response, "$.data.series.id");

        notifications(owner)
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].title").value("Recurring booking awaiting approval"))
                .andExpect(jsonPath("$.data.content[0].message", containsString("3 occurrences")))
                .andExpect(jsonPath("$.data.content[0].bookingId").isNotEmpty());

        mockMvc.perform(post("/api/v1/booking-series/" + seriesId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isOk());
        notifications(staff)
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].title").value("Recurring booking confirmed"));

        mockMvc.perform(post("/api/v1/booking-series/" + seriesId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Project cancelled\"}"))
                .andExpect(status().isOk());
        notifications(staff)
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].title").value("Recurring booking cancelled"))
                .andExpect(jsonPath("$.data.content[0].message", containsString("Project cancelled")));
        assertEquals(1, unread(owner));
    }

    @Test
    void anUnapprovedBookingThatExpires_tellsTheOrganizer() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String bookingId = insertBooking(roomId, staff.userId(), hoursFromNow(-3), hoursFromNow(-2), "PENDING");
        jdbc.update("insert into booking_participants (booking_id, user_id) values (?, ?)",
                UUID.fromString(bookingId), UUID.fromString(colleague.userId()));

        assertTrue(maintenance.expireUnapprovedBookings(100) >= 1);

        notifications(staff)
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].type").value("BOOKING_CANCELLED"))
                .andExpect(jsonPath("$.data.content[0].title").value("Booking expired"))
                .andExpect(jsonPath("$.data.content[0].message", containsString("not approved in time")));
        notifications(colleague)
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].title").value("Booking cancelled"));
        assertEquals(0, unread(owner));
    }

    @Test
    void theNotificationApi_listsMarksAndCounts() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        createBooking(staff, roomId, at(9), at(10), 2);
        createBooking(staff, roomId, at(11), at(12), 2);
        createBooking(staff, roomId, at(13), at(14), 2);
        assertEquals(3, unread(owner));

        List<String> newestFirst = ids(notifications(owner));
        List<String> oldestFirst = ids(notifications(owner, "sort", "createdAt,asc"));
        assertEquals(3, newestFirst.size());
        assertEquals(newestFirst.get(0), oldestFirst.get(2));
        assertEquals(newestFirst.get(2), oldestFirst.get(0));

        notifications(owner, "size", "2", "page", "1")
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.content.length()").value(1));

        String first = newestFirst.get(0);
        String readAt = JsonPath.read(markRead(owner, first)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.read").value(true))
                .andExpect(jsonPath("$.data.readAt").isNotEmpty())
                .andReturn().getResponse().getContentAsString(), "$.data.readAt");
        assertEquals(2, unread(owner));
        // marking it again changes nothing
        String again = JsonPath.read(markRead(owner, first).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.data.readAt");
        assertTrue(
                Duration.between(Instant.parse(readAt), Instant.parse(again)).abs().toMillis() < 10
        );

        notifications(owner, "unread", "true")
                .andExpect(jsonPath("$.data.totalElements").value(2));

        // somebody else's notification does not exist for you
        markRead(staff, newestFirst.get(1)).andExpect(status().isNotFound());
        markRead(owner, UUID.randomUUID().toString()).andExpect(status().isNotFound());
        assertEquals(2, unread(owner));

        mockMvc.perform(post("/api/v1/notifications/read-all")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updated").value(2));
        assertEquals(0, unread(owner));
        notifications(owner, "unread", "true").andExpect(jsonPath("$.data.totalElements").value(0));
        notifications(owner).andExpect(jsonPath("$.data.totalElements").value(3));

        notifications(owner, "sort", "type")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unsupported sort field: type"));
        mockMvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/notifications/unread-count")).andExpect(status().isUnauthorized());
    }

    @Test
    void aBookingThatFails_leavesNoNotificationBehind() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        createBooking(owner, roomId, at(9), at(10), 2);

        postBooking(staff, roomId, at(9), at(10), 2).andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/booking-series")
                        .header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roomId\":\"" + roomId + "\",\"title\":\"Standup\",\"startTime\":\"09:00\","
                                + "\"endTime\":\"09:30\",\"startDate\":\"2030-06-03\",\"endDate\":\"2030-06-05\","
                                + "\"frequency\":\"DAILY\",\"attendeeCount\":2}"))
                .andExpect(status().isConflict());

        assertEquals(0, unread(owner));
        assertEquals(0, stored(owner.userId()));
    }

    @Test
    void inactiveUsersAndOtherOrganizations_areLeftOut() throws Exception {
        TestSession owner = registerOrganization();
        TestSession leaver = createUserAndLogin(owner, "ADMIN");
        TestSession staff = createUserAndLogin(owner, "STAFF");
        TestSession otherOrg = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);

        mockMvc.perform(patch("/api/v1/users/" + leaver.userId() + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isOk());
        createBooking(staff, roomId, at(9), at(10), 2);

        assertEquals(1, unread(owner));
        assertEquals(0, stored(leaver.userId()));
        assertEquals(0, stored(otherOrg.userId()));
    }

    @Test
    void oldReadNotifications_areRemoved_whileUnreadOnesStay() throws Exception {
        TestSession owner = registerOrganization();
        UUID userId = UUID.fromString(owner.userId());
        jdbc.update("insert into notifications (user_id, notification_type, channel, title, message, "
                + "notification_status, sent_at, read_at) values (?, 'BOOKING_CREATED', 'IN_APP', 'Old read', 'x', "
                + "'READ', now(), now() - interval '100 days')", userId);
        jdbc.update("insert into notifications (user_id, notification_type, channel, title, message, "
                + "notification_status, sent_at, read_at) values (?, 'BOOKING_CREATED', 'IN_APP', 'Old unread', 'x', "
                + "'SENT', now() - interval '100 days', null)", userId);
        jdbc.update("insert into notifications (user_id, notification_type, channel, title, message, "
                + "notification_status, sent_at, read_at) values (?, 'BOOKING_CREATED', 'IN_APP', 'Recent read', 'x', "
                + "'READ', now(), now() - interval '1 day')", userId);

        assertTrue(housekeeping.purgeReadNotifications() >= 1);

        assertEquals(2, stored(owner.userId()));
        notifications(owner)
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[?(@.title == 'Old read')]").isEmpty());
    }

    // ---------- helpers ----------

    // 2030-06-03 is a Monday
    private static String at(int hour) {
        return "2030-06-03T%02d:00:00Z".formatted(hour);
    }

    private ResultActions notifications(TestSession actor, String... params) throws Exception {
        var request = get("/api/v1/notifications").header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()));
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request);
    }

    private int unread(TestSession actor) throws Exception {
        String json = mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Number count = JsonPath.read(json, "$.data.count");
        return count.intValue();
    }

    private int stored(String userId) {
        Integer count = jdbc.queryForObject(
                "select count(*) from notifications where user_id = ? and channel = 'IN_APP'",
                Integer.class, UUID.fromString(userId));
        return count == null ? 0 : count;
    }

    private List<String> ids(ResultActions result) throws Exception {
        String json = result.andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.data.content[*].id");
    }

    private ResultActions markRead(TestSession actor, String notificationId) throws Exception {
        return mockMvc.perform(post("/api/v1/notifications/" + notificationId + "/read")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    private ResultActions action(TestSession actor, String bookingId, String action) throws Exception {
        return mockMvc.perform(post("/api/v1/bookings/" + bookingId + "/" + action)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    private void invite(TestSession organizer, String bookingId, String userId) throws Exception {
        mockMvc.perform(post("/api/v1/bookings/" + bookingId + "/participants")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\":[\"" + userId + "\"]}"))
                .andExpect(status().isCreated());
    }

    private String moveJson(String roomId, String start, String end) {
        return "{\"roomId\":\"" + roomId + "\",\"title\":\"Team sync\",\"startTime\":\"" + start
                + "\",\"endTime\":\"" + end + "\",\"attendeeCount\":2}";
    }

    private ResultActions move(TestSession actor, String bookingId, String json) throws Exception {
        return mockMvc.perform(put("/api/v1/bookings/" + bookingId)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }
}
