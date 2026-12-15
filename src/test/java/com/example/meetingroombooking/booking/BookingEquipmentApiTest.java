package com.example.meetingroombooking.booking;

import com.example.meetingroombooking.support.AbstractApiTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BookingEquipmentApiTest extends AbstractApiTest {

    @Test
    void equipmentChosenWhenBooking_isStoredAndListedByName() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String projector = createRoomEquipment(owner, roomId, "Projector", 2);
        String cables = createRoomEquipment(owner, roomId, "HDMI Cable", 5);

        String response = postBookingWith(staff, roomId, at(9), at(10), array(sel(projector, 1), sel(cables, 3)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String bookingId = JsonPath.read(response, "$.data.id");

        getEquipments(staff, bookingId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].equipmentName").value("HDMI Cable"))
                .andExpect(jsonPath("$.data[0].quantity").value(3))
                .andExpect(jsonPath("$.data[1].equipmentName").value("Projector"))
                .andExpect(jsonPath("$.data[1].quantity").value(1))
                .andExpect(jsonPath("$.data[1].icon").value("package"));

        String plain = createBooking(staff, roomId, at(11), at(12), 2);
        getEquipments(staff, plain).andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void replace_changesTheWholeSelection_andAnEmptyListClearsIt() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String projector = createRoomEquipment(owner, roomId, "Projector", 2);
        String mic = createRoomEquipment(owner, roomId, "Microphone", 4);
        String bookingId = createBooking(staff, roomId, at(9), at(10), 2);

        putEquipments(staff, bookingId, "{\"equipment\":" + array(sel(projector, 2), sel(mic, 1)) + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        putEquipments(staff, bookingId, "{\"equipment\":" + array(sel(mic, 4)) + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].equipmentName").value("Microphone"))
                .andExpect(jsonPath("$.data[0].quantity").value(4));
        getEquipments(staff, bookingId).andExpect(jsonPath("$.data.length()").value(1));

        putEquipments(staff, bookingId, "{\"equipment\":[]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        getEquipments(staff, bookingId).andExpect(jsonPath("$.data.length()").value(0));

        putEquipments(staff, bookingId, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void invalidSelections_areRejected_andABadBookingRequestLeavesNothingBehind() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        TestSession otherOrg = registerOrganization();
        String branchId = defaultBranchId(owner);
        String roomId = createRoom(owner, branchId, "Room A", 10);
        String otherRoom = createRoom(owner, branchId, "Room B", 10);
        String projector = createRoomEquipment(owner, roomId, "Projector", 2);
        String micOfOtherRoom = createRoomEquipment(owner, otherRoom, "Microphone", 2);
        String brokenTv = createRoomEquipment(owner, roomId, "Broken TV", 1);
        mockMvc.perform(patch("/api/v1/rooms/" + roomId + "/equipments/" + brokenTv + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isOk());
        String foreignRoom = createRoom(otherOrg, defaultBranchId(otherOrg), "Foreign Room", 10);
        String foreignItem = createRoomEquipment(otherOrg, foreignRoom, "Foreign Projector", 2);
        String bookingId = createBooking(staff, roomId, at(9), at(10), 2);

        putSelection(staff, bookingId, sel(projector, 3))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Projector: only 2 available in this room"));
        putSelection(staff, bookingId, sel(projector, 0))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        putEquipments(staff, bookingId, "{\"equipment\":" + array(sel(projector, 1), sel(projector, 2)) + "}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("equipment contains duplicates"));
        putSelection(staff, bookingId, sel(micOfOtherRoom, 1)).andExpect(status().isNotFound());
        putSelection(staff, bookingId, sel(brokenTv, 1)).andExpect(status().isNotFound());
        putSelection(staff, bookingId, sel(foreignItem, 1)).andExpect(status().isNotFound());
        putSelection(staff, bookingId, sel(UUID.randomUUID().toString(), 1)).andExpect(status().isNotFound());

        // a booking request with a bad selection is rolled back completely: the slot stays free
        postBookingWith(staff, roomId, at(11), at(12), array(sel(projector, 99)))
                .andExpect(status().isBadRequest());
        postBookingWith(staff, roomId, at(11), at(12), array(sel(micOfOtherRoom, 1)))
                .andExpect(status().isNotFound());
        postBooking(staff, roomId, at(11), at(12), 2).andExpect(status().isCreated());
    }

    @Test
    void onlyTheOrganizerAndAdmins_canChange_andInviteesCanLook() throws Exception {
        TestSession owner = registerOrganization();
        TestSession organizer = createUserAndLogin(owner, "STAFF");
        TestSession colleague = createUserAndLogin(owner, "STAFF");
        TestSession stranger = createUserAndLogin(owner, "STAFF");
        TestSession admin = createUserAndLogin(owner, "ADMIN");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String projector = createRoomEquipment(owner, roomId, "Projector", 2);
        String bookingId = createBooking(organizer, roomId, at(9), at(10), 2);
        putSelection(organizer, bookingId, sel(projector, 1)).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/bookings/" + bookingId + "/participants")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\":[\"" + colleague.userId() + "\"]}"))
                .andExpect(status().isCreated());

        getEquipments(colleague, bookingId).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1));
        getEquipments(admin, bookingId).andExpect(status().isOk());
        getEquipments(stranger, bookingId).andExpect(status().isNotFound());

        putSelection(colleague, bookingId, sel(projector, 2)).andExpect(status().isNotFound());
        putSelection(stranger, bookingId, sel(projector, 2)).andExpect(status().isNotFound());
        putSelection(admin, bookingId, sel(projector, 2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].quantity").value(2));
    }

    @Test
    void cancelledOrEndedBookings_cannotChangeEquipment() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String projector = createRoomEquipment(owner, roomId, "Projector", 2);
        String bookingId = createBooking(staff, roomId, at(9), at(10), 2);
        cancelBooking(staff, bookingId, null).andExpect(status().isOk());

        putSelection(staff, bookingId, sel(projector, 1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_BOOKING_STATE"))
                .andExpect(jsonPath("$.message").value(
                        "Equipment can only be changed on pending or confirmed bookings (current status: CANCELLED)"));

        String ended = insertBooking(roomId, staff.userId(), hoursFromNow(-3), hoursFromNow(-2), "CONFIRMED");
        putSelection(staff, ended, sel(projector, 1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The booking has already ended"));
    }

    @Test
    void reschedule_keepsReplacesOrDropsTheSelection() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String branchId = defaultBranchId(owner);
        String roomA = createRoom(owner, branchId, "Room A", 10);
        String roomB = createRoom(owner, branchId, "Room B", 10);
        String projector = createRoomEquipment(owner, roomA, "Projector", 2);
        String mic = createRoomEquipment(owner, roomB, "Microphone", 3);
        String bookingId = postBookingWith(staff, roomA, at(9), at(10), array(sel(projector, 1)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()
                .transform(body -> JsonPath.<String>read(body, "$.data.id"));

        // same room, no equipment field: the selection is kept
        move(staff, bookingId, moveJson(roomA, at(11), at(12), ""))
                .andExpect(status().isOk());
        getEquipments(staff, bookingId)
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].quantity").value(1));

        // same room, with an equipment list: it replaces the selection
        move(staff, bookingId, moveJson(roomA, at(11), at(12), withEquipment(array(sel(projector, 2)))))
                .andExpect(status().isOk());
        getEquipments(staff, bookingId).andExpect(jsonPath("$.data[0].quantity").value(2));

        // another room, no equipment field: the old room's items cannot follow
        move(staff, bookingId, moveJson(roomB, at(11), at(12), ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roomId").value(roomB));
        getEquipments(staff, bookingId).andExpect(jsonPath("$.data.length()").value(0));
        String history = mockMvc.perform(get("/api/v1/bookings/" + bookingId + "/history")
                        .header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andReturn().getResponse().getContentAsString();
        List<String> reasons = JsonPath.read(history, "$.data[*].reason");
        assertTrue(reasons.stream().anyMatch(r -> r != null && r.contains("equipment selection removed")));

        // back to the first room with a fresh selection
        move(staff, bookingId, moveJson(roomA, at(11), at(12), withEquipment(array(sel(projector, 1)))))
                .andExpect(status().isOk());
        getEquipments(staff, bookingId)
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].equipmentName").value("Projector"));

        // an item of the other room is refused, and nothing changes
        move(staff, bookingId, moveJson(roomA, at(13), at(14), withEquipment(array(sel(mic, 1)))))
                .andExpect(status().isNotFound());
        getEquipments(staff, bookingId).andExpect(jsonPath("$.data[0].equipmentName").value("Projector"));
        mockMvc.perform(get("/api/v1/bookings/" + bookingId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andExpect(jsonPath("$.data.startTime").value(org.hamcrest.Matchers.startsWith("2030-06-03T11:00")));
    }

    @Test
    void reservedEquipment_cannotBeShrunkOrDeactivated_whileUpcomingBookingsHoldIt() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String projector = createRoomEquipment(owner, roomId, "Projector", 4);
        String bookingId = postBookingWith(staff, roomId, at(9), at(10), array(sel(projector, 3)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()
                .transform(body -> JsonPath.<String>read(body, "$.data.id"));

        updateStock(owner, roomId, projector, "Projector", 2)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Upcoming bookings reserve up to 3 of this equipment"));
        updateStock(owner, roomId, projector, "Projector", 3).andExpect(status().isOk());

        setEquipmentStatus(owner, roomId, projector, "INACTIVE")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Upcoming bookings still reserve this equipment"));

        // a cancelled booking no longer holds the equipment
        cancelBooking(staff, bookingId, null).andExpect(status().isOk());
        updateStock(owner, roomId, projector, "Projector", 1).andExpect(status().isOk());
        setEquipmentStatus(owner, roomId, projector, "INACTIVE").andExpect(status().isOk());
    }

    @Test
    void aFinishedBooking_doesNotBlockChangesToTheEquipment() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String mic = createRoomEquipment(owner, roomId, "Microphone", 4);
        String ended = insertBooking(roomId, staff.userId(), hoursFromNow(-3), hoursFromNow(-2), "CONFIRMED");
        jdbc.update("insert into booking_equipment (booking_id, meeting_room_equipment_id, quantity) values (?, ?, 4)",
                UUID.fromString(ended), UUID.fromString(mic));

        updateStock(owner, roomId, mic, "Microphone", 1).andExpect(status().isOk());
        setEquipmentStatus(owner, roomId, mic, "INACTIVE").andExpect(status().isOk());
    }

    @Test
    void bookingsAtDifferentTimes_canEachTakeTheFullStock() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String projector = createRoomEquipment(owner, roomId, "Projector", 2);

        // a room's bookings never overlap, so the stock is free again for the next booking
        postBookingWith(staff, roomId, at(9), at(10), array(sel(projector, 2))).andExpect(status().isCreated());
        postBookingWith(owner, roomId, at(11), at(12), array(sel(projector, 2))).andExpect(status().isCreated());
    }

    @Test
    void anotherOrganization_cannotSeeOrChangeTheSelection() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        TestSession otherOrg = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room A", 10);
        String projector = createRoomEquipment(owner, roomId, "Projector", 2);
        String bookingId = createBooking(staff, roomId, at(9), at(10), 2);
        putSelection(staff, bookingId, sel(projector, 1)).andExpect(status().isOk());

        getEquipments(otherOrg, bookingId).andExpect(status().isNotFound());
        putSelection(otherOrg, bookingId, sel(projector, 2)).andExpect(status().isNotFound());

        // and cannot book its own room with the equipment of this organization
        String ownRoom = createRoom(otherOrg, defaultBranchId(otherOrg), "Own Room", 10);
        postBookingWith(otherOrg, ownRoom, at(9), at(10), array(sel(projector, 1))).andExpect(status().isNotFound());

        getEquipments(staff, bookingId).andExpect(jsonPath("$.data.length()").value(1));
    }

    // 2030-06-03 is a Monday
    private static String at(int hour) {
        return "2030-06-03T%02d:00:00Z".formatted(hour);
    }

    private static String sel(String equipmentId, int quantity) {
        return "{\"equipmentId\":\"" + equipmentId + "\",\"quantity\":" + quantity + "}";
    }

    private static String array(String... items) {
        return "[" + String.join(",", items) + "]";
    }

    private static String withEquipment(String array) {
        return ",\"equipment\":" + array;
    }

    private ResultActions postBookingWith(TestSession actor, String roomId, String start, String end,
                                          String equipmentArray) throws Exception {
        String body = """
                {"roomId":"%s","title":"Team sync","startTime":"%s","endTime":"%s",
                 "attendeeCount":2,"equipment":%s}
                """.formatted(roomId, start, end, equipmentArray);
        return mockMvc.perform(post("/api/v1/bookings")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private String moveJson(String roomId, String start, String end, String equipmentPart) {
        return "{\"roomId\":\"" + roomId + "\",\"title\":\"Moved\",\"startTime\":\"" + start
                + "\",\"endTime\":\"" + end + "\",\"attendeeCount\":2" + equipmentPart + "}";
    }

    private ResultActions move(TestSession actor, String bookingId, String json) throws Exception {
        return mockMvc.perform(put("/api/v1/bookings/" + bookingId)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions getEquipments(TestSession actor, String bookingId) throws Exception {
        return mockMvc.perform(get("/api/v1/bookings/" + bookingId + "/equipments")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    private ResultActions putEquipments(TestSession actor, String bookingId, String json) throws Exception {
        return mockMvc.perform(put("/api/v1/bookings/" + bookingId + "/equipments")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions putSelection(TestSession actor, String bookingId, String selection) throws Exception {
        return putEquipments(actor, bookingId, "{\"equipment\":" + array(selection) + "}");
    }

    private ResultActions updateStock(TestSession actor, String roomId, String equipmentId, String name,
                                      int quantity) throws Exception {
        return mockMvc.perform(put("/api/v1/rooms/" + roomId + "/equipments/" + equipmentId)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"equipmentName\":\"" + name + "\",\"quantity\":" + quantity + "}"));
    }

    private ResultActions setEquipmentStatus(TestSession actor, String roomId, String equipmentId, String newStatus)
            throws Exception {
        return mockMvc.perform(patch("/api/v1/rooms/" + roomId + "/equipments/" + equipmentId + "/status")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + newStatus + "\"}"));
    }
}