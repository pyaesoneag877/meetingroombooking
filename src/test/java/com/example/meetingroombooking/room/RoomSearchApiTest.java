package com.example.meetingroombooking.room;

import com.example.meetingroombooking.support.AbstractApiTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RoomSearchApiTest extends AbstractApiTest {

    private static final byte[] PNG_HEADER = {
            (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0
    };

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void availability_excludesOverlappingBookings_butAllowsBackToBack() throws Exception {
        TestSession owner = registerOrganization();
        String branchId = defaultBranchId(owner);
        String roomA = createRoom(owner, branchId, "Room A", 8);
        createRoom(owner, branchId, "Room B", 8);
        insertBooking(roomA, owner.userId(), "2030-06-01T09:00:00Z", "2030-06-01T10:00:00Z", "CONFIRMED");

        // overlaps at the end of the booking
        searchAvailable(owner, "2030-06-01T09:30:00Z", "2030-06-01T10:30:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].roomName").value("Room B"));

        // overlaps at the start of the booking
        searchAvailable(owner, "2030-06-01T08:30:00Z", "2030-06-01T09:30:00Z")
                .andExpect(jsonPath("$.data.totalElements").value(1));

        // fully contains the booking
        searchAvailable(owner, "2030-06-01T08:00:00Z", "2030-06-01T11:00:00Z")
                .andExpect(jsonPath("$.data.totalElements").value(1));

        // back-to-back before and after: both rooms are free
        searchAvailable(owner, "2030-06-01T08:00:00Z", "2030-06-01T09:00:00Z")
                .andExpect(jsonPath("$.data.totalElements").value(2));
        searchAvailable(owner, "2030-06-01T10:00:00Z", "2030-06-01T11:00:00Z")
                .andExpect(jsonPath("$.data.totalElements").value(2));
    }

    @Test
    void cancelledBookings_doNotBlockAvailability() throws Exception {
        TestSession owner = registerOrganization();
        String branchId = defaultBranchId(owner);
        String roomA = createRoom(owner, branchId, "Room A", 8);
        createRoom(owner, branchId, "Room B", 8);
        insertBooking(roomA, owner.userId(), "2030-06-01T09:00:00Z", "2030-06-01T10:00:00Z", "CANCELLED");

        searchAvailable(owner, "2030-06-01T09:00:00Z", "2030-06-01T10:00:00Z")
                .andExpect(jsonPath("$.data.totalElements").value(2));
    }

    @Test
    void invalidAvailabilityParameters_return400() throws Exception {
        TestSession owner = registerOrganization();
        String auth = bearer(owner.accessToken());

        mockMvc.perform(get("/api/v1/rooms")
                        .param("availableFrom", "2030-06-01T09:00:00Z")
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("availableFrom and availableTo must be provided together"));

        searchAvailable(owner, "2030-06-01T09:00:00Z", "2030-06-01T09:00:00Z")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("availableTo must be after availableFrom"));

        searchAvailable(owner, "tomorrow", "2030-06-01T09:00:00Z")
                .andExpect(status().isBadRequest());
    }

    @Test
    void equipmentFilter_requiresEveryRequestedIcon_andIgnoresInactiveEquipment() throws Exception {
        TestSession owner = registerOrganization();
        String branchId = defaultBranchId(owner);
        String roomA = createRoom(owner, branchId, "Room A", 8);
        String roomB = createRoom(owner, branchId, "Room B", 8);
        String roomC = createRoom(owner, branchId, "Room C", 8);
        addEquipment(owner, roomA, "Projector", "projector");
        addEquipment(owner, roomA, "TV", "tv");
        addEquipment(owner, roomB, "Projector", "projector");
        String inactive = addEquipment(owner, roomC, "Projector", "projector");
        mockMvc.perform(patch("/api/v1/rooms/" + roomC + "/equipments/" + inactive + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isOk());

        searchEquipment(owner, "projector").andExpect(jsonPath("$.data.totalElements").value(2));
        searchEquipment(owner, "projector", "tv")
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].roomName").value("Room A"));
        searchEquipment(owner, "whiteboard").andExpect(jsonPath("$.data.totalElements").value(0));
        // icon keys are matched case-insensitively
        searchEquipment(owner, "PROJECTOR").andExpect(jsonPath("$.data.totalElements").value(2));
    }

    @Test
    void searchResult_includesPrimaryImageAndEquipmentIcons() throws Exception {
        TestSession owner = registerOrganization();
        String branchId = defaultBranchId(owner);
        String gallery = createRoom(owner, branchId, "Gallery", 10);
        createRoom(owner, branchId, "Plain Room", 10);
        addEquipment(owner, gallery, "Projector", "projector");
        addEquipment(owner, gallery, "HDMI Cable", "cable");
        mockMvc.perform(multipart("/api/v1/rooms/" + gallery + "/images")
                        .file(new MockMultipartFile("file", "photo.png", "image/png", PNG_HEADER))
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/rooms")
                        .param("sort", "roomName,asc")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].roomName").value("Gallery"))
                .andExpect(jsonPath("$.data.content[0].primaryImageUrl").isNotEmpty())
                .andExpect(jsonPath("$.data.content[0].equipmentIcons.length()").value(2))
                .andExpect(jsonPath("$.data.content[0].equipmentIcons[0]").value("cable"))
                .andExpect(jsonPath("$.data.content[0].equipmentIcons[1]").value("projector"))
                .andExpect(jsonPath("$.data.content[1].roomName").value("Plain Room"))
                .andExpect(jsonPath("$.data.content[1].primaryImageUrl").isEmpty())
                .andExpect(jsonPath("$.data.content[1].equipmentIcons.length()").value(0));
    }

    @Test
    void pagination_combinesWithFilters() throws Exception {
        TestSession owner = registerOrganization();
        String branchId = defaultBranchId(owner);
        createRoom(owner, branchId, "Hall 1", 12);
        createRoom(owner, branchId, "Hall 2", 12);
        createRoom(owner, branchId, "Hall 3", 12);
        createRoom(owner, branchId, "Booth", 4);

        mockMvc.perform(get("/api/v1/rooms")
                        .param("minCapacity", "10")
                        .param("size", "2")
                        .param("page", "1")
                        .param("sort", "roomName,asc")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].roomName").value("Hall 3"));
    }

    @Test
    void staff_canSearchAvailability_butSeesOnlyActiveRooms() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String branchId = defaultBranchId(owner);
        String booked = createRoom(owner, branchId, "Booked Room", 8);
        createRoom(owner, branchId, "Free Room", 8);
        String closed = createRoom(owner, branchId, "Closed Room", 8);
        insertBooking(booked, owner.userId(), "2030-06-01T09:00:00Z", "2030-06-01T10:00:00Z", "PENDING");
        setRoomStatus(owner, closed, "INACTIVE").andExpect(status().isOk());

        searchAvailable(staff, "2030-06-01T09:00:00Z", "2030-06-01T10:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].roomName").value("Free Room"));
    }

    private ResultActions searchAvailable(TestSession actor, String from, String to) throws Exception {
        return mockMvc.perform(get("/api/v1/rooms")
                .param("availableFrom", from)
                .param("availableTo", to)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    private ResultActions searchEquipment(TestSession actor, String... icons) throws Exception {
        return mockMvc.perform(get("/api/v1/rooms")
                .param("equipment", icons)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    private String addEquipment(TestSession actor, String roomId, String name, String icon) throws Exception {
        String body = "{\"equipmentName\":\"" + name + "\",\"quantity\":1,\"icon\":\"" + icon + "\"}";
        String response = mockMvc.perform(post("/api/v1/rooms/" + roomId + "/equipments")
                        .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data.id");
    }

    // there is no booking API yet (Day 16), so the rows are inserted directly
    private void insertBooking(String roomId, String userId, String start, String end, String bookingStatus) {
        jdbcTemplate.update("""
                insert into booking (meeting_room_id, user_id, title, start_time, end_time, booking_status)
                values (?, ?, 'Test booking', '%s'::timestamptz, '%s'::timestamptz, ?)
                """.formatted(start, end), UUID.fromString(roomId), UUID.fromString(userId), bookingStatus);
    }
}