package com.example.meetingroombooking.auth;

import com.example.meetingroombooking.support.AbstractApiTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthApiTest extends AbstractApiTest {

    @Test
    void login_wrongPassword_returns401() throws Exception {
        TestSession owner = registerOrganization();
        String body = """
                {"organizationSlug":"%s","email":"%s","password":"WrongPass1"}
                """.formatted(owner.slug(), owner.email());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid credentials"));
    }

    @Test
    void protectedEndpoint_withoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void publicEndpoint_ignoresInvalidBearerHeader() throws Exception {
        TestSession owner = registerOrganization();
        String body = """
                {"organizationSlug":"%s","email":"%s","password":"%s"}
                """.formatted(owner.slug(), owner.email(), PASSWORD);

        mockMvc.perform(post("/api/v1/auth/login")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-real-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
    }

    @Test
    void refresh_rotatesToken_andDetectsReuse() throws Exception {
        TestSession owner = registerOrganization();
        String firstRefresh = owner.refreshToken();

        String response = refresh(firstRefresh)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String secondRefresh = JsonPath.read(response, "$.data.refreshToken");

        // reusing an already-rotated token is treated as theft...
        refresh(firstRefresh).andExpect(status().isUnauthorized());
        // ...and revokes the whole token family, including the newest token
        refresh(secondRefresh).andExpect(status().isUnauthorized());
    }

    @Test
    void logout_revokesRefreshToken() throws Exception {
        TestSession owner = registerOrganization();

        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + owner.refreshToken() + "\"}"))
                .andExpect(status().isOk());

        refresh(owner.refreshToken()).andExpect(status().isUnauthorized());
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken + "\"}"));
    }
}