package com.example.meetingroombooking.support;

import com.jayway.jsonpath.JsonPath;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.List;
import java.util.TimeZone;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractApiTest {

    static {
        // the application does this in main(); tests never call main(), and Hibernate shifts
        // LocalTime columns using the JVM default zone because hibernate.jdbc.time_zone is UTC
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    protected static final String PASSWORD = "Secret123";

    @Autowired
    protected MockMvc mockMvc;

    public record TestSession(
            String accessToken,
            String refreshToken,
            String userId,
            String organizationId,
            String slug,
            String email) {
    }

    /** Registers a brand-new organization and opens its head office around the clock. */
    protected TestSession registerOrganization() throws Exception {
        TestSession owner = registerOrganizationRaw();
        openAllDay(owner, defaultBranchId(owner));
        return owner;
    }

    protected static final String PLATFORM_KEY = "test-platform-key-test-platform-key-1234";

    /** Creates an organization the way the developer does, then signs its owner in; working hours stay as they are. */
    protected TestSession registerOrganizationRaw() throws Exception {
        String slug = "org-" + shortId();
        String email = "owner@" + slug + ".test";
        provisionOrganization(slug, email, PLATFORM_KEY).andExpect(status().isCreated());
        return login(slug, email, PASSWORD);
    }

    /** The call of the developer: a null key leaves the header out. */
    protected ResultActions provisionOrganization(String slug, String email, String platformKey) throws Exception {
        String body = """
                {"organizationName":"Test %s","slug":"%s","ownerName":"Owner","email":"%s","password":"%s"}
                """.formatted(slug, slug, email, PASSWORD);
        var request = post("/api/v1/platform/organizations")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        if (platformKey != null) {
            request.header("X-Platform-Key", platformKey);
        }
        return mockMvc.perform(request);
    }

    protected TestSession login(String slug, String email, String password) throws Exception {
        String body = """
                {"organizationSlug":"%s","email":"%s","password":"%s"}
                """.formatted(slug, email, password);

        String response = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return toSession(response, slug, email);
    }

    protected ResultActions postUser(TestSession actor, String email, String role) throws Exception {
        String body = """
                {"name":"User %s","email":"%s","password":"%s","role":"%s"}
                """.formatted(email, email, PASSWORD, role);

        return mockMvc.perform(post("/api/v1/users")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    /** Creates a user (expects 201) and returns the new user's id. */
    protected String createUser(TestSession actor, String email, String role) throws Exception {
        String response = postUser(actor, email, role)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data.id");
    }

    /** Creates a user with the given role inside the actor's organization and logs that user in. */
    protected TestSession createUserAndLogin(TestSession actor, String role) throws Exception {
        String email = role.toLowerCase(Locale.ROOT) + "-" + shortId() + "@" + actor.slug() + ".test";
        createUser(actor, email, role);
        return login(actor.slug(), email, PASSWORD);
    }

    protected ResultActions postBranch(TestSession actor, String name) throws Exception {
        return mockMvc.perform(post("/api/v1/branches")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"branchName\":\"" + name + "\"}"));
    }

    protected String createBranch(TestSession actor, String name) throws Exception {
        String response = postBranch(actor, name)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String branchId = JsonPath.read(response, "$.data.id");
        openAllDay(actor, branchId);
        return branchId;
    }

    /** Sets working hours of 00:00-23:59:59 on all seven days so time-of-day never gets in a test's way. */
    protected void openAllDay(TestSession actor, String branchId) throws Exception {
        StringBuilder days = new StringBuilder();
        for (String day : List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY")) {
            if (days.length() > 0) {
                days.append(',');
            }
            days.append("{\"dayOfWeek\":\"").append(day)
                    .append("\",\"closed\":false,\"openTime\":\"00:00\",\"closeTime\":\"23:59:59\"}");
        }
        mockMvc.perform(put("/api/v1/branches/" + branchId + "/working-hours")
                        .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"days\":[" + days + "]}"))
                .andExpect(status().isOk());
    }

    protected ResultActions setBranchStatus(TestSession actor, String branchId, String newStatus) throws Exception {
        return mockMvc.perform(patch("/api/v1/branches/" + branchId + "/status")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + newStatus + "\"}"));
    }

    // a freshly registered organization has exactly one branch ("Head Office")
    protected String defaultBranchId(TestSession owner) throws Exception {
        String response = mockMvc.perform(get("/api/v1/branches")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data.content[0].id");
    }

    protected String roomJson(String branchId, String name, int capacity) {
        return """
                {"roomName":"%s","branchId":"%s","location":"Floor 2","capacity":%d,"description":"Test room"}
                """.formatted(name, branchId, capacity);
    }

    protected ResultActions postRoom(TestSession actor, String json) throws Exception {
        return mockMvc.perform(post("/api/v1/rooms")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    protected String createRoom(TestSession actor, String branchId, String name, int capacity) throws Exception {
        String response = postRoom(actor, roomJson(branchId, name, capacity))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data.id");
    }

    protected ResultActions setRoomStatus(TestSession actor, String roomId, String newStatus) throws Exception {
        return mockMvc.perform(patch("/api/v1/rooms/" + roomId + "/status")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + newStatus + "\"}"));
    }

    protected ResultActions postBooking(TestSession actor, String roomId, String start, String end, int attendees)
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

    protected String createBooking(TestSession actor, String roomId, String start, String end, int attendees)
            throws Exception {
        String response = postBooking(actor, roomId, start, end, attendees)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data.id");
    }

    /** Cancels a booking; a null reason sends no request body at all. */
    protected ResultActions cancelBooking(TestSession actor, String bookingId, String reason) throws Exception {
        var request = post("/api/v1/bookings/" + bookingId + "/cancel")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()));
        if (reason != null) {
            request.contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"" + reason + "\"}");
        }
        return mockMvc.perform(request);
    }

    @Autowired
    protected JdbcTemplate jdbc;

    protected Instant hoursFromNow(long hours) {
        return Instant.now().plus(Duration.ofHours(hours));
    }

    // bookings in the past cannot be created through the API, so they are inserted directly
    protected String insertBooking(String roomId, String userId, Instant start, Instant end, String bookingStatus) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into booking (id, meeting_room_id, user_id, title, start_time, end_time, booking_status)
                values (?, ?, ?, 'Seeded booking', ?::timestamptz, ?::timestamptz, ?)
                """, id, UUID.fromString(roomId), UUID.fromString(userId),
                start.toString(), end.toString(), bookingStatus);
        return id.toString();
    }

    protected String createRoomEquipment(TestSession actor, String roomId, String name, int quantity)
            throws Exception {
        String response = mockMvc.perform(post("/api/v1/rooms/" + roomId + "/equipments")
                        .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"equipmentName\":\"" + name + "\",\"quantity\":" + quantity + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data.id");
    }

    protected static String bearer(String token) {
        return "Bearer " + token;
    }

    protected static String shortId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private TestSession toSession(String response, String slug, String email) {
        String accessToken = JsonPath.read(response, "$.data.accessToken");
        String refreshToken = JsonPath.read(response, "$.data.refreshToken");
        String userId = JsonPath.read(response, "$.data.user.id");
        String organizationId = JsonPath.read(response, "$.data.user.organizationId");
        return new TestSession(accessToken, refreshToken, userId, organizationId, slug, email);
    }
}