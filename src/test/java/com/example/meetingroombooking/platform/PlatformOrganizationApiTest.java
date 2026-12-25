package com.example.meetingroombooking.platform;

import com.example.meetingroombooking.support.AbstractApiTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.util.Locale;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PlatformOrganizationApiTest extends AbstractApiTest {

    @Test
    void theDeveloperCreatesAnOrganizationWithItsOwner_andNoTokensAreHandedOut() throws Exception {
        String slug = "org-" + shortId();
        String email = "boss@" + slug + ".test";
        String body = """
                {"organizationName":"Acme","slug":"%s","timeZone":"Asia/Yangon",
                 "ownerName":"Aye","email":"%s","password":"Secret123"}
                """.formatted(slug, email);

        mockMvc.perform(post("/api/v1/platform/organizations")
                        .header("X-Platform-Key", PLATFORM_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.slug").value(slug))
                .andExpect(jsonPath("$.data.organizationName").value("Acme"))
                .andExpect(jsonPath("$.data.timeZone").value("Asia/Yangon"))
                .andExpect(jsonPath("$.data.ownerName").value("Aye"))
                .andExpect(jsonPath("$.data.ownerEmail").value(email))
                .andExpect(jsonPath("$.data.organizationId").isNotEmpty())
                .andExpect(jsonPath("$.data.ownerId").isNotEmpty())
                .andExpect(jsonPath("$.data.accessToken").doesNotExist())
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist());

        // the owner signs in with the password that was handed over, and the organization has its head office
        TestSession owner = login(slug, email, "Secret123");
        mockMvc.perform(get("/api/v1/branches")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].branchName").value("Head Office"));
    }

    @Test
    void withoutTheKeyOrWithAWrongOne_nothingIsCreated() throws Exception {
        String slug = "org-" + shortId();
        String email = "boss@" + slug + ".test";

        provisionOrganization(slug, email, null)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Invalid platform key"));
        provisionOrganization(slug, email, "not-the-key").andExpect(status().isUnauthorized());
        provisionOrganization(slug, email, PLATFORM_KEY.toUpperCase(Locale.ROOT)).andExpect(status().isUnauthorized());

        // being the owner of another organization is no substitute for the key
        TestSession otherOwner = registerOrganization();
        mockMvc.perform(post("/api/v1/platform/organizations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherOwner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"organizationName":"Sneaky","slug":"%s","ownerName":"X","email":"%s","password":"Secret123"}
                                """.formatted(slug, email)))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"organizationSlug":"%s","email":"%s","password":"%s"}
                                """.formatted(slug, email, PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aSlugThatIsTakenIsRefused() throws Exception {
        TestSession existing = registerOrganization();

        provisionOrganization(existing.slug(), "someone@other.test", PLATFORM_KEY)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_RESOURCE"));
    }

    @Test
    void anInvalidBodyIsExplained_butTheKeyIsCheckedFirst() throws Exception {
        String invalid = """
                {"organizationName":"Acme","slug":"Bad Slug","ownerName":"Aye",
                 "email":"aye@acme.test","password":"short"}
                """;

        mockMvc.perform(post("/api/v1/platform/organizations")
                        .header("X-Platform-Key", PLATFORM_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(2));

        // without the key the body is not even looked at
        mockMvc.perform(post("/api/v1/platform/organizations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalid))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void theOldPublicRegistrationIsGone() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"organizationName":"Acme","slug":"acme-%s","ownerName":"Aye",
                                 "email":"aye@acme.test","password":"Secret123"}
                                """.formatted(shortId())))
                .andExpect(status().isUnauthorized());
    }
}