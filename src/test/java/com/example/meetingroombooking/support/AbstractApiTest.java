package com.example.meetingroombooking.support;

import com.jayway.jsonpath.JsonPath;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Locale;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractApiTest {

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

    /** Registers a brand-new organization with a unique slug and returns the owner's session. */
    protected TestSession registerOrganization() throws Exception {
        String slug = "org-" + shortId();
        String email = "owner@" + slug + ".test";
        String body = """
                {"organizationName":"Test %s","slug":"%s","ownerName":"Owner","email":"%s","password":"%s"}
                """.formatted(slug, slug, email, PASSWORD);

        String response = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return toSession(response, slug, email);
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