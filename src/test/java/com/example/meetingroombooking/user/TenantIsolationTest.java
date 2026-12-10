package com.example.meetingroombooking.user;

import com.example.meetingroombooking.support.AbstractApiTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TenantIsolationTest extends AbstractApiTest {

    @Test
    void userOfAnotherOrganization_isNotFound_forGetUpdateAndStatusChange() throws Exception {
        TestSession orgA = registerOrganization();
        TestSession orgB = registerOrganization();
        String staffInA = createUser(orgA, "staff-" + shortId() + "@" + orgA.slug() + ".test", "STAFF");
        String authB = bearer(orgB.accessToken());

        mockMvc.perform(get("/api/v1/users/" + staffInA).header(HttpHeaders.AUTHORIZATION, authB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));

        mockMvc.perform(put("/api/v1/users/" + staffInA)
                        .header(HttpHeaders.AUTHORIZATION, authB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hacked\",\"role\":\"STAFF\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/v1/users/" + staffInA + "/status")
                        .header(HttpHeaders.AUTHORIZATION, authB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void userList_containsOnlyOwnOrganization() throws Exception {
        TestSession orgA = registerOrganization();
        TestSession orgB = registerOrganization();
        createUser(orgA, "staff-" + shortId() + "@" + orgA.slug() + ".test", "STAFF");
        createUser(orgA, "staff-" + shortId() + "@" + orgA.slug() + ".test", "STAFF");

        mockMvc.perform(get("/api/v1/users").header(HttpHeaders.AUTHORIZATION, bearer(orgA.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3));

        mockMvc.perform(get("/api/v1/users").header(HttpHeaders.AUTHORIZATION, bearer(orgB.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    void organizationUpdate_doesNotAffectAnotherOrganization() throws Exception {
        TestSession orgA = registerOrganization();
        TestSession orgB = registerOrganization();

        mockMvc.perform(put("/api/v1/organization")
                        .header(HttpHeaders.AUTHORIZATION, bearer(orgA.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"organizationName\":\"Renamed A\",\"timeZone\":\"UTC\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/organization").header(HttpHeaders.AUTHORIZATION, bearer(orgB.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.slug").value(orgB.slug()))
                .andExpect(jsonPath("$.data.organizationName").value("Test " + orgB.slug()));
    }

    @Test
    void cannotAssignBranchOfAnotherOrganization() throws Exception {
        TestSession orgA = registerOrganization();
        TestSession orgB = registerOrganization();

        String ownerOfA = mockMvc.perform(get("/api/v1/users/" + orgA.userId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(orgA.accessToken())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String branchOfA = JsonPath.read(ownerOfA, "$.data.branchId");

        String body = """
                {"name":"Sneaky","email":"sneaky-%s@%s.test","password":"%s","role":"STAFF","branchId":"%s"}
                """.formatted(shortId(), orgB.slug(), PASSWORD, branchOfA);

        mockMvc.perform(post("/api/v1/users")
                        .header(HttpHeaders.AUTHORIZATION, bearer(orgB.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound());
    }
}