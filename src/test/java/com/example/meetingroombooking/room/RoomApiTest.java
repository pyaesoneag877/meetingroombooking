package com.example.meetingroombooking.room;

import com.example.meetingroombooking.support.AbstractApiTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RoomApiTest extends AbstractApiTest {

    @Test
    void createRoom_returnsRoom_andAppearsInList() throws Exception {
        TestSession owner = registerOrganization();
        String branchId = defaultBranchId(owner);

        postRoom(owner, roomJson(branchId, "Board Room", 12))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.roomName").value("Board Room"))
                .andExpect(jsonPath("$.data.capacity").value(12))
                .andExpect(jsonPath("$.data.branchId").value(branchId))
                .andExpect(jsonPath("$.data.branchName").value("Head Office"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        mockMvc.perform(get("/api/v1/rooms").header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    void staff_canReadActiveRooms_butCannotCreate() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String branchId = defaultBranchId(owner);
        createRoom(owner, branchId, "Open Room", 6);

        mockMvc.perform(get("/api/v1/rooms").header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        postRoom(staff, roomJson(branchId, "Sneaky Room", 4)).andExpect(status().isForbidden());
    }

    @Test
    void duplicateRoomName_isRejectedPerBranch_butAllowedInAnotherBranch() throws Exception {
        TestSession owner = registerOrganization();
        String headOffice = defaultBranchId(owner);
        String annex = createBranch(owner, "Annex");
        createRoom(owner, headOffice, "Room A", 8);

        postRoom(owner, roomJson(headOffice, "room a", 8))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_RESOURCE"));

        postRoom(owner, roomJson(annex, "Room A", 8)).andExpect(status().isCreated());
    }

    @Test
    void invalidCapacity_returns400() throws Exception {
        TestSession owner = registerOrganization();
        String branchId = defaultBranchId(owner);

        postRoom(owner, roomJson(branchId, "Zero Room", 0))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(1));

        postRoom(owner, roomJson(branchId, "Huge Room", 2000)).andExpect(status().isBadRequest());
    }

    @Test
    void cannotUseBranchOfAnotherOrganization() throws Exception {
        TestSession orgA = registerOrganization();
        TestSession orgB = registerOrganization();
        String branchOfA = defaultBranchId(orgA);

        postRoom(orgB, roomJson(branchOfA, "Stolen Room", 5)).andExpect(status().isNotFound());
    }

    @Test
    void cannotCreateRoomInInactiveBranch() throws Exception {
        TestSession owner = registerOrganization();
        String closed = createBranch(owner, "Closed");
        setBranchStatus(owner, closed, "INACTIVE").andExpect(status().isOk());

        postRoom(owner, roomJson(closed, "Ghost Room", 5))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Branch is inactive"));
    }

    @Test
    void update_changesDetails_andMovesRoomToAnotherBranch() throws Exception {
        TestSession owner = registerOrganization();
        String headOffice = defaultBranchId(owner);
        String annex = createBranch(owner, "Annex");
        String roomId = createRoom(owner, headOffice, "Movable", 5);
        createRoom(owner, annex, "Taken", 5);

        putRoom(owner, roomId, roomJson(annex, "Moved Room", 20))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roomName").value("Moved Room"))
                .andExpect(jsonPath("$.data.capacity").value(20))
                .andExpect(jsonPath("$.data.branchId").value(annex))
                .andExpect(jsonPath("$.data.branchName").value("Annex"));

        putRoom(owner, roomId, roomJson(annex, "taken", 20)).andExpect(status().isConflict());
    }

    @Test
    void inactiveRoom_isHiddenFromNonAdmins() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String branchId = defaultBranchId(owner);
        createRoom(owner, branchId, "Visible", 6);
        String hidden = createRoom(owner, branchId, "Hidden", 6);

        setRoomStatus(owner, hidden, "INACTIVE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("INACTIVE"));

        mockMvc.perform(get("/api/v1/rooms/" + hidden)
                        .header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/rooms").header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andExpect(jsonPath("$.data.totalElements").value(1));

        mockMvc.perform(get("/api/v1/rooms").header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(jsonPath("$.data.totalElements").value(2));
    }

    @Test
    void inactiveRoom_cannotBeActivated_whileItsBranchIsInactive() throws Exception {
        TestSession owner = registerOrganization();
        String annex = createBranch(owner, "Annex");
        String roomId = createRoom(owner, annex, "Annex Room", 4);

        setRoomStatus(owner, roomId, "INACTIVE").andExpect(status().isOk());
        setBranchStatus(owner, annex, "INACTIVE").andExpect(status().isOk());

        setRoomStatus(owner, roomId, "ACTIVE")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    void branch_cannotBeDeactivated_whileItHasActiveRooms() throws Exception {
        TestSession owner = registerOrganization();
        String annex = createBranch(owner, "Annex");
        String roomId = createRoom(owner, annex, "Annex Room", 4);

        setBranchStatus(owner, annex, "INACTIVE")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        setRoomStatus(owner, roomId, "INACTIVE").andExpect(status().isOk());
        setBranchStatus(owner, annex, "INACTIVE").andExpect(status().isOk());
    }

    @Test
    void roomOfAnotherOrganization_isNotFound() throws Exception {
        TestSession orgA = registerOrganization();
        TestSession orgB = registerOrganization();
        String roomOfA = createRoom(orgA, defaultBranchId(orgA), "Secret Room", 9);
        String authB = bearer(orgB.accessToken());

        mockMvc.perform(get("/api/v1/rooms/" + roomOfA).header(HttpHeaders.AUTHORIZATION, authB))
                .andExpect(status().isNotFound());

        putRoom(orgB, roomOfA, roomJson(defaultBranchId(orgB), "Hacked", 5)).andExpect(status().isNotFound());
        setRoomStatus(orgB, roomOfA, "INACTIVE").andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/rooms").header(HttpHeaders.AUTHORIZATION, authB))
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void list_filtersByCapacityBranchAndSearch() throws Exception {
        TestSession owner = registerOrganization();
        String headOffice = defaultBranchId(owner);
        String annex = createBranch(owner, "Annex");
        createRoom(owner, headOffice, "Small Room", 4);
        createRoom(owner, headOffice, "Big Hall", 50);
        createRoom(owner, annex, "Big Annex", 30);
        String auth = bearer(owner.accessToken());

        mockMvc.perform(get("/api/v1/rooms").param("minCapacity", "10").header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(jsonPath("$.data.totalElements").value(2));

        mockMvc.perform(get("/api/v1/rooms")
                        .param("minCapacity", "10")
                        .param("branchId", annex)
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(jsonPath("$.data.totalElements").value(1));

        mockMvc.perform(get("/api/v1/rooms").param("q", "hall").header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].roomName").value("Big Hall"));
    }

    @Test
    void list_rejectsUnsupportedSortField() throws Exception {
        TestSession owner = registerOrganization();

        mockMvc.perform(get("/api/v1/rooms")
                        .param("sort", "branch,asc")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unsupported sort field: branch"));
    }

    private String roomJson(String branchId, String name, int capacity) {
        return """
                {"roomName":"%s","branchId":"%s","location":"Floor 2","capacity":%d,"description":"Test room"}
                """.formatted(name, branchId, capacity);
    }

    private ResultActions postRoom(TestSession actor, String json) throws Exception {
        return mockMvc.perform(post("/api/v1/rooms")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions putRoom(TestSession actor, String roomId, String json) throws Exception {
        return mockMvc.perform(put("/api/v1/rooms/" + roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private String createRoom(TestSession actor, String branchId, String name, int capacity) throws Exception {
        String response = postRoom(actor, roomJson(branchId, name, capacity))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data.id");
    }

    private ResultActions setRoomStatus(TestSession actor, String roomId, String newStatus) throws Exception {
        return mockMvc.perform(patch("/api/v1/rooms/" + roomId + "/status")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + newStatus + "\"}"));
    }
}