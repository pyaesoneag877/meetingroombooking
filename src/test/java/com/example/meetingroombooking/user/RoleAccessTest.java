package com.example.meetingroombooking.user;

import com.example.meetingroombooking.support.AbstractApiTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RoleAccessTest extends AbstractApiTest {

    private static final String ORG_UPDATE = "{\"organizationName\":\"Renamed Co\",\"timeZone\":\"Asia/Yangon\"}";

    @Test
    void staff_cannotListUsers() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");

        mockMvc.perform(get("/api/v1/users")
                        .header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void staff_canReadOrganization_butCannotUpdateIt() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");

        mockMvc.perform(get("/api/v1/organization")
                        .header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.slug").value(owner.slug()));

        mockMvc.perform(put("/api/v1/organization")
                        .header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ORG_UPDATE))
                .andExpect(status().isForbidden());
    }

    @Test
    void owner_canUpdateOrganization() throws Exception {
        TestSession owner = registerOrganization();

        mockMvc.perform(put("/api/v1/organization")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ORG_UPDATE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.organizationName").value("Renamed Co"))
                .andExpect(jsonPath("$.data.timeZone").value("Asia/Yangon"));
    }

    @Test
    void admin_canCreateStaff_butNotAdminOrOwner() throws Exception {
        TestSession owner = registerOrganization();
        TestSession admin = createUserAndLogin(owner, "ADMIN");

        postUser(admin, "staff-" + shortId() + "@" + owner.slug() + ".test", "STAFF")
                .andExpect(status().isCreated());
        postUser(admin, "admin-" + shortId() + "@" + owner.slug() + ".test", "ADMIN")
                .andExpect(status().isForbidden());
        postUser(admin, "owner-" + shortId() + "@" + owner.slug() + ".test", "OWNER")
                .andExpect(status().isForbidden());
    }

    @Test
    void owner_cannotAssignOwnerRole() throws Exception {
        TestSession owner = registerOrganization();

        postUser(owner, "second-owner-" + shortId() + "@" + owner.slug() + ".test", "OWNER")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void admin_cannotModifyOwnerOrThemselves() throws Exception {
        TestSession owner = registerOrganization();
        TestSession admin = createUserAndLogin(owner, "ADMIN");
        String body = "{\"name\":\"Changed\",\"role\":\"STAFF\"}";

        mockMvc.perform(put("/api/v1/users/" + owner.userId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/users/" + admin.userId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
    }
}