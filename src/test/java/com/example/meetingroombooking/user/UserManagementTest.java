package com.example.meetingroombooking.user;

import com.example.meetingroombooking.support.AbstractApiTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.util.Locale;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserManagementTest extends AbstractApiTest {

    @Test
    void createUser_duplicateEmail_isRejectedCaseInsensitively() throws Exception {
        TestSession owner = registerOrganization();
        String email = "dup-" + shortId() + "@" + owner.slug() + ".test";
        createUser(owner, email, "STAFF");

        postUser(owner, email.toUpperCase(Locale.ROOT), "STAFF")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_RESOURCE"));
    }

    @Test
    void deactivatedUser_cannotLogin() throws Exception {
        TestSession owner = registerOrganization();
        String email = "staff-" + shortId() + "@" + owner.slug() + ".test";
        String staffId = createUser(owner, email, "STAFF");

        mockMvc.perform(patch("/api/v1/users/" + staffId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("INACTIVE"));

        String body = """
                {"organizationSlug":"%s","email":"%s","password":"%s"}
                """.formatted(owner.slug(), email, PASSWORD);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Account is inactive"));
    }

    @Test
    void roleChange_revokesTheUsersRefreshTokens() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");

        mockMvc.perform(put("/api/v1/users/" + staff.userId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Promoted\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("ADMIN"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + staff.refreshToken() + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void changePassword_requiresCurrentPassword_andRevokesOldSessions() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String auth = bearer(staff.accessToken());

        mockMvc.perform(post("/api/v1/users/me/password")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"WrongPass1\",\"newPassword\":\"NewSecret1\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/users/me/password")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"NewSecret1\"}"))
                .andExpect(status().isOk());

        login(owner.slug(), staff.email(), "NewSecret1");

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"organizationSlug":"%s","email":"%s","password":"%s"}
                                """.formatted(owner.slug(), staff.email(), PASSWORD)))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + staff.refreshToken() + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void listUsers_rejectsUnsupportedSortField() throws Exception {
        TestSession owner = registerOrganization();

        mockMvc.perform(get("/api/v1/users")
                        .param("sort", "passwordHash,asc")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unsupported sort field: passwordHash"));
    }

    @Test
    void listUsers_filtersByRole() throws Exception {
        TestSession owner = registerOrganization();
        createUser(owner, "staff-" + shortId() + "@" + owner.slug() + ".test", "STAFF");
        createUser(owner, "staff-" + shortId() + "@" + owner.slug() + ".test", "STAFF");
        createUser(owner, "cust-" + shortId() + "@" + owner.slug() + ".test", "CUSTOMER");

        mockMvc.perform(get("/api/v1/users")
                        .param("role", "STAFF")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));
    }
}