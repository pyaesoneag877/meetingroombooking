package com.example.meetingroombooking.organization;

import com.example.meetingroombooking.common.exception.BadRequestException;
import com.example.meetingroombooking.organization.service.WorkingHoursPolicy;
import com.example.meetingroombooking.support.AbstractApiTest;
import com.jayway.jsonpath.JsonPath;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WorkingHoursApiTest extends AbstractApiTest {

    @Autowired
    private WorkingHoursPolicy policy;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void admin_setsWorkingHours_andTheyAreReturnedMondayToSunday() throws Exception {
        TestSession owner = registerOrganization();
        String branchId = defaultBranchId(owner);

        putHours(owner, branchId, week("09:00", "18:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days.length()").value(7))
                .andExpect(jsonPath("$.data.days[0].dayOfWeek").value("MONDAY"))
                .andExpect(jsonPath("$.data.days[0].closed").value(false))
                .andExpect(jsonPath("$.data.days[0].openTime", startsWith("09:00")))
                .andExpect(jsonPath("$.data.days[0].closeTime", startsWith("18:00")))
                .andExpect(jsonPath("$.data.days[5].dayOfWeek").value("SATURDAY"))
                .andExpect(jsonPath("$.data.days[5].closed").value(true))
                .andExpect(jsonPath("$.data.days[5].openTime").isEmpty());

        getHours(owner, branchId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days.length()").value(7));
    }



    @Test
    void invalidPayloads_return400() throws Exception {
        TestSession owner = registerOrganization();
        String branchId = defaultBranchId(owner);

        // only 6 days
        putHours(owner, branchId, "{\"days\":[" + String.join(",",
                day("MONDAY", false, "09:00", "18:00"), day("TUESDAY", false, "09:00", "18:00"),
                day("WEDNESDAY", false, "09:00", "18:00"), day("THURSDAY", false, "09:00", "18:00"),
                day("FRIDAY", false, "09:00", "18:00"), day("SATURDAY", true, null, null)) + "]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        // Monday appears twice
        putHours(owner, branchId, weekOf(
                day("MONDAY", false, "09:00", "18:00"), day("TUESDAY", false, "09:00", "18:00"),
                day("WEDNESDAY", false, "09:00", "18:00"), day("THURSDAY", false, "09:00", "18:00"),
                day("FRIDAY", false, "09:00", "18:00"), day("SATURDAY", true, null, null),
                day("MONDAY", true, null, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Duplicate day: MONDAY"));

        // a closed day must not carry times
        putHours(owner, branchId, weekWith(day("SUNDAY", true, "09:00", "18:00")))
                .andExpect(status().isBadRequest());

        // closeTime before openTime
        putHours(owner, branchId, weekWith(day("SUNDAY", false, "18:00", "09:00")))
                .andExpect(status().isBadRequest());

        // an open day needs both times
        putHours(owner, branchId, weekWith(day("SUNDAY", false, null, null)))
                .andExpect(status().isBadRequest());

        // nothing was saved by the failed requests
        getHours(owner, branchId)
                .andExpect(jsonPath("$.data.days[0].openTime", startsWith("00:00")));
    }

    @Test
    void putReplacesTheWholeWeek_withoutCreatingDuplicates() throws Exception {
        TestSession owner = registerOrganization();
        String branchId = defaultBranchId(owner);

        putHours(owner, branchId, week("09:00", "18:00")).andExpect(status().isOk());
        putHours(owner, branchId, week("08:00", "17:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days.length()").value(7))
                .andExpect(jsonPath("$.data.days[0].openTime", startsWith("08:00")));

        getHours(owner, branchId)
                .andExpect(jsonPath("$.data.days.length()").value(7))
                .andExpect(jsonPath("$.data.days[4].closeTime", startsWith("17:00")));
    }

    @Test
    void staff_canReadWorkingHours_butCannotChangeThem() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String branchId = defaultBranchId(owner);
        putHours(owner, branchId, week("09:00", "18:00")).andExpect(status().isOk());

        getHours(staff, branchId).andExpect(status().isOk());
        putHours(staff, branchId, week("00:00", "23:00")).andExpect(status().isForbidden());
    }

    @Test
    void workingHoursOfAnotherOrganization_areNotFound() throws Exception {
        TestSession orgA = registerOrganization();
        TestSession orgB = registerOrganization();
        String branchOfA = defaultBranchId(orgA);
        putHours(orgA, branchOfA, week("09:00", "18:00")).andExpect(status().isOk());

        getHours(orgB, branchOfA).andExpect(status().isNotFound());
        putHours(orgB, branchOfA, week("00:00", "23:00")).andExpect(status().isNotFound());
        getHours(orgA, branchOfA).andExpect(jsonPath("$.data.days[0].openTime", startsWith("09:00")));
    }

    @Test
    void inactiveBranch_workingHoursAreHiddenFromNonAdmins() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String annex = createBranch(owner, "Annex");
        setBranchStatus(owner, annex, "INACTIVE").andExpect(status().isOk());

        getHours(staff, annex).andExpect(status().isNotFound());
        getHours(owner, annex).andExpect(status().isOk());
    }

    @Test
    void roomSearch_excludesRoomsOfBranchesThatAreClosedInTheWindow() throws Exception {
        TestSession owner = registerOrganization();
        String headOffice = defaultBranchId(owner);
        String annex = createBranch(owner, "Annex");
        createRoom(owner, headOffice, "Main Room", 8);
        createRoom(owner, annex, "Annex Room", 8);
        // the head office is restricted to Monday-Friday 09:00-18:00; the annex is open around the clock (UTC)
        putHours(owner, headOffice, week("09:00", "18:00")).andExpect(status().isOk());

        // Monday 2030-06-03, inside the hours: both rooms
        searchAvailable(owner, "2030-06-03T10:00:00Z", "2030-06-03T11:00:00Z")
                .andExpect(jsonPath("$.data.totalElements").value(2));
        // exactly the opening hours: both rooms
        searchAvailable(owner, "2030-06-03T09:00:00Z", "2030-06-03T18:00:00Z")
                .andExpect(jsonPath("$.data.totalElements").value(2));
        // starts before opening: only the annex (no restriction)
        searchAvailable(owner, "2030-06-03T08:00:00Z", "2030-06-03T09:30:00Z")
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].roomName").value("Annex Room"));
        // ends after closing
        searchAvailable(owner, "2030-06-03T17:30:00Z", "2030-06-03T18:30:00Z")
                .andExpect(jsonPath("$.data.totalElements").value(1));
        // Saturday 2030-06-01: the head office is closed
        searchAvailable(owner, "2030-06-01T10:00:00Z", "2030-06-01T11:00:00Z")
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].roomName").value("Annex Room"));
        // crosses midnight: no branch can host it
        searchAvailable(owner, "2030-06-03T23:00:00Z", "2030-06-04T01:00:00Z")
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void policy_acceptsBookingsInsideHours_andRejectsOutsideOrClosedDays() throws Exception {
        TestSession owner = registerOrganization();
        String branchId = defaultBranchId(owner);
        UUID branch = UUID.fromString(branchId);
        UUID organization = UUID.fromString(owner.organizationId());
        putHours(owner, branchId, week("09:00", "18:00")).andExpect(status().isOk());

        assertDoesNotThrow(() -> policy.requireOpen(branch, organization,
                Instant.parse("2030-06-03T09:00:00Z"), Instant.parse("2030-06-03T10:00:00Z")));

        BadRequestException afterClosing = assertThrows(BadRequestException.class,
                () -> policy.requireOpen(branch, organization,
                        Instant.parse("2030-06-03T17:30:00Z"), Instant.parse("2030-06-03T18:30:00Z")));
        org.junit.jupiter.api.Assertions.assertTrue(afterClosing.getMessage().contains("working hours"));

        BadRequestException saturday = assertThrows(BadRequestException.class,
                () -> policy.requireOpen(branch, organization,
                        Instant.parse("2030-06-01T10:00:00Z"), Instant.parse("2030-06-01T11:00:00Z")));
        org.junit.jupiter.api.Assertions.assertEquals("The branch is closed on SATURDAY", saturday.getMessage());
    }

    @Test
    void policy_readsTheHoursInTheOrganizationsTimeZone() throws Exception {
        TestSession owner = registerOrganization();
        String branchId = defaultBranchId(owner);
        UUID branch = UUID.fromString(branchId);
        UUID organization = UUID.fromString(owner.organizationId());

        mockMvc.perform(put("/api/v1/organization")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"organizationName\":\"Yangon Co\",\"timeZone\":\"Asia/Yangon\"}"))
                .andExpect(status().isOk());
        putHours(owner, branchId, week("09:00", "18:00")).andExpect(status().isOk());

        // 03:00Z is 09:30 in Yangon (UTC+6:30): inside the hours
        assertDoesNotThrow(() -> policy.requireOpen(branch, organization,
                Instant.parse("2030-06-03T03:00:00Z"), Instant.parse("2030-06-03T04:00:00Z")));
        // 02:00Z is 08:30 in Yangon: before opening
        assertThrows(BadRequestException.class, () -> policy.requireOpen(branch, organization,
                Instant.parse("2030-06-03T02:00:00Z"), Instant.parse("2030-06-03T03:00:00Z")));
    }

    @Test
    void registeredOrganization_andNewBranches_getDefaultWorkingHours() throws Exception {
        TestSession owner = registerOrganizationRaw();
        getHours(owner, defaultBranchId(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days.length()").value(7))
                .andExpect(jsonPath("$.data.days[0].closed").value(false))
                .andExpect(jsonPath("$.data.days[0].openTime", startsWith("09:00")))
                .andExpect(jsonPath("$.data.days[0].closeTime", startsWith("18:00")))
                .andExpect(jsonPath("$.data.days[5].closed").value(true))
                .andExpect(jsonPath("$.data.days[6].closed").value(true));

        String response = postBranch(owner, "Annex")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String annexId = JsonPath.read(response, "$.data.id");
        getHours(owner, annexId)
                .andExpect(jsonPath("$.data.days.length()").value(7))
                .andExpect(jsonPath("$.data.days[0].openTime", startsWith("09:00")))
                .andExpect(jsonPath("$.data.days[5].closed").value(true));
    }

    @Test
    void createBranch_withWorkingHours_usesThem() throws Exception {
        TestSession owner = registerOrganization();

        String response = mockMvc.perform(post("/api/v1/branches")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"branchName\":\"Custom\",\"workingHours\":" + week("10:00", "16:00") + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String branchId = JsonPath.read(response, "$.data.id");

        getHours(owner, branchId)
                .andExpect(jsonPath("$.data.days[0].openTime", startsWith("10:00")))
                .andExpect(jsonPath("$.data.days[0].closeTime", startsWith("16:00")))
                .andExpect(jsonPath("$.data.days[6].closed").value(true));
    }

    @Test
    void createBranch_withInvalidWorkingHours_createsNothing() throws Exception {
        TestSession owner = registerOrganization();
        String auth = bearer(owner.accessToken());

        // one day instead of seven: rejected by validation
        mockMvc.perform(post("/api/v1/branches")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"branchName\":\"Broken\",\"workingHours\":{\"days\":["
                                + day("MONDAY", false, "09:00", "18:00") + "]}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        // seven entries but Monday twice: rejected by the service, so the branch is rolled back
        String duplicateMonday = weekOf(
                day("MONDAY", false, "09:00", "18:00"), day("TUESDAY", false, "09:00", "18:00"),
                day("WEDNESDAY", false, "09:00", "18:00"), day("THURSDAY", false, "09:00", "18:00"),
                day("FRIDAY", false, "09:00", "18:00"), day("SATURDAY", true, null, null),
                day("MONDAY", true, null, null));
        mockMvc.perform(post("/api/v1/branches")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"branchName\":\"Broken\",\"workingHours\":" + duplicateMonday + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Duplicate day: MONDAY"));

        mockMvc.perform(get("/api/v1/branches").header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    void policy_treatsABranchWithoutWorkingHoursRowsAsClosed() throws Exception {
        TestSession owner = registerOrganization();
        String branchId = defaultBranchId(owner);
        jdbcTemplate.update("delete from branch_working_hours where branch_id = ?", UUID.fromString(branchId));

        BadRequestException failure = assertThrows(BadRequestException.class, () -> policy.requireOpen(
                UUID.fromString(branchId), UUID.fromString(owner.organizationId()),
                Instant.parse("2030-06-03T10:00:00Z"), Instant.parse("2030-06-03T11:00:00Z")));
        org.junit.jupiter.api.Assertions.assertEquals(
                "The branch has no working hours configured", failure.getMessage());
    }

    private String path(String branchId) {
        return "/api/v1/branches/" + branchId + "/working-hours";
    }

    private ResultActions getHours(TestSession actor, String branchId) throws Exception {
        return mockMvc.perform(get(path(branchId))
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    private ResultActions putHours(TestSession actor, String branchId, String json) throws Exception {
        return mockMvc.perform(put(path(branchId))
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions searchAvailable(TestSession actor, String from, String to) throws Exception {
        return mockMvc.perform(get("/api/v1/rooms")
                .param("availableFrom", from)
                .param("availableTo", to)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    private String day(String dayOfWeek, boolean closed, String open, String close) {
        StringBuilder json = new StringBuilder("{\"dayOfWeek\":\"" + dayOfWeek + "\",\"closed\":" + closed);
        if (open != null) {
            json.append(",\"openTime\":\"").append(open).append("\"");
        }
        if (close != null) {
            json.append(",\"closeTime\":\"").append(close).append("\"");
        }
        return json.append("}").toString();
    }

    private String weekOf(String... days) {
        return "{\"days\":[" + String.join(",", days) + "]}";
    }

    // Monday-Friday open, Saturday and Sunday closed
    private String week(String open, String close) {
        return weekOf(
                day("MONDAY", false, open, close), day("TUESDAY", false, open, close),
                day("WEDNESDAY", false, open, close), day("THURSDAY", false, open, close),
                day("FRIDAY", false, open, close),
                day("SATURDAY", true, null, null), day("SUNDAY", true, null, null));
    }

    // a full valid week where only Sunday is replaced by the given entry
    private String weekWith(String sunday) {
        return weekOf(
                day("MONDAY", false, "09:00", "18:00"), day("TUESDAY", false, "09:00", "18:00"),
                day("WEDNESDAY", false, "09:00", "18:00"), day("THURSDAY", false, "09:00", "18:00"),
                day("FRIDAY", false, "09:00", "18:00"), day("SATURDAY", true, null, null), sunday);
    }


}