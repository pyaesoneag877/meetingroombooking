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

class EquipmentApiTest extends AbstractApiTest {

    @Test
    void admin_createsEquipment_andItAppearsInList() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Board Room", 10);

        postEquipment(owner, roomId, equipmentJson("Projector", 2))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.equipmentName").value("Projector"))
                .andExpect(jsonPath("$.data.quantity").value(2))
                .andExpect(jsonPath("$.data.roomId").value(roomId))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        mockMvc.perform(get(path(roomId)).header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].equipmentName").value("Projector"));
    }

    @Test
    void staff_canReadEquipment_butCannotCreate() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Open Room", 6);
        createEquipment(owner, roomId, "Whiteboard", 1);

        mockMvc.perform(get(path(roomId)).header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        postEquipment(staff, roomId, equipmentJson("Sneaky Item", 1)).andExpect(status().isForbidden());
    }

    @Test
    void duplicateName_isRejectedPerRoom_butAllowedInAnotherRoom() throws Exception {
        TestSession owner = registerOrganization();
        String branchId = defaultBranchId(owner);
        String roomA = createRoom(owner, branchId, "Room A", 6);
        String roomB = createRoom(owner, branchId, "Room B", 6);
        createEquipment(owner, roomA, "Projector", 1);

        postEquipment(owner, roomA, equipmentJson("projector", 1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_RESOURCE"));

        postEquipment(owner, roomB, equipmentJson("Projector", 1)).andExpect(status().isCreated());
    }

    @Test
    void invalidInput_returns400() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room", 6);

        postEquipment(owner, roomId, equipmentJson("Projector", 0))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        postEquipment(owner, roomId, equipmentJson("   ", 1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.length()").value(1));
    }

    @Test
    void update_changesNameAndQuantity_butRejectsNameOfAnotherItem() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room", 6);
        String projector = createEquipment(owner, roomId, "Projector", 1);
        createEquipment(owner, roomId, "HDMI Cable", 4);

        putEquipment(owner, roomId, projector, equipmentJson("Projector 4K", 3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.equipmentName").value("Projector 4K"))
                .andExpect(jsonPath("$.data.quantity").value(3));

        putEquipment(owner, roomId, projector, equipmentJson("hdmi cable", 3))
                .andExpect(status().isConflict());

        // renaming an item to a different casing of its own name is allowed
        putEquipment(owner, roomId, projector, equipmentJson("PROJECTOR 4K", 3))
                .andExpect(status().isOk());
    }

    @Test
    void inactiveEquipment_isHiddenFromNonAdmins() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Room", 6);
        createEquipment(owner, roomId, "Projector", 1);
        String hidden = createEquipment(owner, roomId, "Whiteboard", 1);

        setEquipmentStatus(owner, roomId, hidden, "INACTIVE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("INACTIVE"));

        mockMvc.perform(get(path(roomId) + "/" + hidden)
                        .header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andExpect(status().isNotFound());

        mockMvc.perform(get(path(roomId)).header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(get(path(roomId)).header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(jsonPath("$.data.length()").value(2));

        mockMvc.perform(get(path(roomId))
                        .param("status", "INACTIVE")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void equipmentOfInactiveRoom_isHiddenFromNonAdmins() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Closed Room", 6);
        createEquipment(owner, roomId, "Projector", 1);
        setRoomStatus(owner, roomId, "INACTIVE").andExpect(status().isOk());

        mockMvc.perform(get(path(roomId)).header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andExpect(status().isNotFound());

        mockMvc.perform(get(path(roomId)).header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void equipmentOfAnotherOrganization_isNotFound() throws Exception {
        TestSession orgA = registerOrganization();
        TestSession orgB = registerOrganization();
        String roomOfA = createRoom(orgA, defaultBranchId(orgA), "Secret Room", 6);
        String equipmentOfA = createEquipment(orgA, roomOfA, "Secret Projector", 1);
        String authB = bearer(orgB.accessToken());

        mockMvc.perform(get(path(roomOfA)).header(HttpHeaders.AUTHORIZATION, authB))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(path(roomOfA) + "/" + equipmentOfA).header(HttpHeaders.AUTHORIZATION, authB))
                .andExpect(status().isNotFound());

        postEquipment(orgB, roomOfA, equipmentJson("Planted Item", 1)).andExpect(status().isNotFound());
        putEquipment(orgB, roomOfA, equipmentOfA, equipmentJson("Hacked", 1)).andExpect(status().isNotFound());
        setEquipmentStatus(orgB, roomOfA, equipmentOfA, "INACTIVE").andExpect(status().isNotFound());
    }

    @Test
    void equipment_cannotBeReachedThroughAnotherRoom() throws Exception {
        TestSession owner = registerOrganization();
        String branchId = defaultBranchId(owner);
        String roomA = createRoom(owner, branchId, "Room A", 6);
        String roomB = createRoom(owner, branchId, "Room B", 6);
        String equipmentOfA = createEquipment(owner, roomA, "Projector", 1);

        mockMvc.perform(get(path(roomB) + "/" + equipmentOfA)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isNotFound());

        putEquipment(owner, roomB, equipmentOfA, equipmentJson("Moved", 1)).andExpect(status().isNotFound());
    }

    @Test
    void icon_defaultsToPackage_canBeSet_andIsValidated() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Room", 6);

        postEquipment(owner, roomId, equipmentJson("Cable", 2))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.icon").value("package"));

        String response = postEquipment(owner, roomId,
                "{\"equipmentName\":\"Projector\",\"quantity\":1,\"icon\":\"projector\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.icon").value("projector"))
                .andReturn().getResponse().getContentAsString();
        String projectorId = JsonPath.read(response, "$.data.id");

        // omitting the icon on update keeps the current one
        putEquipment(owner, roomId, projectorId, equipmentJson("Projector", 2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.icon").value("projector"));

        postEquipment(owner, roomId,
                "{\"equipmentName\":\"Bad\",\"quantity\":1,\"icon\":\"Bad Icon!\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    private String path(String roomId) {
        return "/api/v1/rooms/" + roomId + "/equipments";
    }

    private String equipmentJson(String name, int quantity) {
        return "{\"equipmentName\":\"" + name + "\",\"quantity\":" + quantity + "}";
    }

    private ResultActions postEquipment(TestSession actor, String roomId, String json) throws Exception {
        return mockMvc.perform(post(path(roomId))
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions putEquipment(TestSession actor, String roomId, String id, String json) throws Exception {
        return mockMvc.perform(put(path(roomId) + "/" + id)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private String createEquipment(TestSession actor, String roomId, String name, int quantity) throws Exception {
        String response = postEquipment(actor, roomId, equipmentJson(name, quantity))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data.id");
    }

    private ResultActions setEquipmentStatus(TestSession actor, String roomId, String id, String newStatus)
            throws Exception {
        return mockMvc.perform(patch(path(roomId) + "/" + id + "/status")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + newStatus + "\"}"));
    }
}