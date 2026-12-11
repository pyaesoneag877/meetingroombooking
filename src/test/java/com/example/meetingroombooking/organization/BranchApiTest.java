package com.example.meetingroombooking.organization;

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

class BranchApiTest extends AbstractApiTest {

    @Test
    void owner_createsBranch_andListContainsDefaultPlusNew() throws Exception {
        TestSession owner = registerOrganization();

        postBranch(owner, "Yangon Office")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.branchName").value("Yangon Office"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        mockMvc.perform(get("/api/v1/branches").header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));
    }

    @Test
    void duplicateBranchName_isRejectedCaseInsensitively() throws Exception {
        TestSession owner = registerOrganization();
        createBranch(owner, "Mandalay");

        postBranch(owner, "mandalay")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_RESOURCE"));
    }

    @Test
    void update_renamesBranch_butRejectsNameOfAnotherBranch() throws Exception {
        TestSession owner = registerOrganization();
        String first = createBranch(owner, "North");
        createBranch(owner, "South");

        mockMvc.perform(put("/api/v1/branches/" + first)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"branchName\":\"North Wing\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.branchName").value("North Wing"));

        mockMvc.perform(put("/api/v1/branches/" + first)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"branchName\":\"south\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void staff_canReadBranches_butCannotCreate() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");

        mockMvc.perform(get("/api/v1/branches").header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        postBranch(staff, "Sneaky Branch").andExpect(status().isForbidden());
    }

    @Test
    void lastActiveBranch_cannotBeDeactivated() throws Exception {
        TestSession owner = registerOrganization();
        String defaultBranch = defaultBranchId(owner);

        setBranchStatus(owner, defaultBranch, "INACTIVE")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    void inactiveBranch_isHiddenFromNonAdmins() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String branchId = createBranch(owner, "Temporary");

        setBranchStatus(owner, branchId, "INACTIVE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("INACTIVE"));

        mockMvc.perform(get("/api/v1/branches/" + branchId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/branches").header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andExpect(jsonPath("$.data.totalElements").value(1));

        mockMvc.perform(get("/api/v1/branches")
                        .param("status", "INACTIVE")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    void branchOfAnotherOrganization_isNotFound() throws Exception {
        TestSession orgA = registerOrganization();
        TestSession orgB = registerOrganization();
        String branchOfA = createBranch(orgA, "Secret Branch");
        String authB = bearer(orgB.accessToken());

        mockMvc.perform(get("/api/v1/branches/" + branchOfA).header(HttpHeaders.AUTHORIZATION, authB))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/api/v1/branches/" + branchOfA)
                        .header(HttpHeaders.AUTHORIZATION, authB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"branchName\":\"Hacked\"}"))
                .andExpect(status().isNotFound());

        setBranchStatus(orgB, branchOfA, "INACTIVE").andExpect(status().isNotFound());
    }

    @Test
    void user_cannotBeAssignedToInactiveBranch() throws Exception {
        TestSession owner = registerOrganization();
        String branchId = createBranch(owner, "Closed Branch");
        setBranchStatus(owner, branchId, "INACTIVE").andExpect(status().isOk());

        String body = """
                {"name":"New Staff","email":"staff-%s@%s.test","password":"%s","role":"STAFF","branchId":"%s"}
                """.formatted(shortId(), owner.slug(), PASSWORD, branchId);

        mockMvc.perform(post("/api/v1/users")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Branch is inactive"));
    }

    private ResultActions postBranch(TestSession actor, String name) throws Exception {
        return mockMvc.perform(post("/api/v1/branches")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"branchName\":\"" + name + "\"}"));
    }

    private String createBranch(TestSession actor, String name) throws Exception {
        String response = postBranch(actor, name)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data.id");
    }

    private ResultActions setBranchStatus(TestSession actor, String branchId, String newStatus) throws Exception {
        return mockMvc.perform(patch("/api/v1/branches/" + branchId + "/status")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + newStatus + "\"}"));
    }

    // a freshly registered organization has exactly one branch ("Head Office")
    private String defaultBranchId(TestSession owner) throws Exception {
        String response = mockMvc.perform(get("/api/v1/branches")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data.content[0].id");
    }
}