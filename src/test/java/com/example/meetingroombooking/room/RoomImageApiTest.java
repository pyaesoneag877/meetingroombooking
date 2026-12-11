package com.example.meetingroombooking.room;

import com.example.meetingroombooking.support.AbstractApiTest;
import com.example.meetingroombooking.support.FakeImageStorage;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RoomImageApiTest extends AbstractApiTest {

    private static final byte[] PNG_HEADER = {
            (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0
    };

    @Autowired
    private FakeImageStorage fakeStorage;

    @Test
    void firstImageBecomesPrimary_andLaterOnesDoNot() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Gallery Room", 8);

        upload(owner, roomId, pngFile())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.primary").value(true))
                .andExpect(jsonPath("$.data.sortOrder").value(0))
                .andExpect(jsonPath("$.data.roomId").value(roomId));

        upload(owner, roomId, pngFile())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.primary").value(false))
                .andExpect(jsonPath("$.data.sortOrder").value(1));

        mockMvc.perform(get(path(roomId)).header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
    }

    @Test
    void staff_canListImages_butCannotUploadOrDelete() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Open Room", 6);
        String imageId = uploadImage(owner, roomId);

        mockMvc.perform(get(path(roomId)).header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        upload(staff, roomId, pngFile()).andExpect(status().isForbidden());

        mockMvc.perform(delete(path(roomId) + "/" + imageId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidFiles_areRejected() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Strict Room", 6);

        // looks like a png by name and Content-Type, but the bytes are text
        upload(owner, roomId, new MockMultipartFile(
                "file", "evil.png", "image/png", "not an image".getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Only JPEG, PNG and WebP images are allowed"));

        upload(owner, roomId, new MockMultipartFile("file", "empty.png", "image/png", new byte[0]))
                .andExpect(status().isBadRequest());

        byte[] tooBig = new byte[2 * 1024 * 1024 + 1];
        System.arraycopy(PNG_HEADER, 0, tooBig, 0, PNG_HEADER.length);
        upload(owner, roomId, new MockMultipartFile("file", "big.png", "image/png", tooBig))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));

        mockMvc.perform(get(path(roomId)).header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void room_canHoldAtMostFiveImages() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Full Room", 6);
        for (int i = 0; i < 5; i++) {
            uploadImage(owner, roomId);
        }

        upload(owner, roomId, pngFile())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    void setPrimary_movesThePrimaryFlag() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Primary Room", 6);
        String first = uploadImage(owner, roomId);
        String second = uploadImage(owner, roomId);

        mockMvc.perform(patch(path(roomId) + "/" + second + "/primary")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.primary").value(true));

        mockMvc.perform(get(path(roomId)).header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(jsonPath("$.data[?(@.id == '" + first + "')].primary").value(false))
                .andExpect(jsonPath("$.data[?(@.id == '" + second + "')].primary").value(true));
    }

    @Test
    void deletingThePrimaryImage_promotesAnotherAndRemovesTheStoredFile() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Delete Room", 6);
        String first = uploadImage(owner, roomId);
        String second = uploadImage(owner, roomId);
        int deletedBefore = fakeStorage.deletedKeys().size();

        mockMvc.perform(delete(path(roomId) + "/" + first)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isOk());

        assertEquals(deletedBefore + 1, fakeStorage.deletedKeys().size());

        mockMvc.perform(get(path(roomId)).header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(second))
                .andExpect(jsonPath("$.data[0].primary").value(true));
    }

    @Test
    void deletedImage_isRemovedFromStorageUsingItsOwnKey() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Key Room", 6);
        String response = upload(owner, roomId, pngFile())
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String imageId = JsonPath.read(response, "$.data.id");
        String url = JsonPath.read(response, "$.data.url");

        mockMvc.perform(delete(path(roomId) + "/" + imageId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isOk());

        String deletedKey = fakeStorage.deletedKeys().get(fakeStorage.deletedKeys().size() - 1);
        assertTrue(url.contains(deletedKey));
    }

    @Test
    void reorder_changesTheOrder_andRejectsIncompleteLists() throws Exception {
        TestSession owner = registerOrganization();
        String roomId = createRoom(owner, defaultBranchId(owner), "Order Room", 6);
        String a = uploadImage(owner, roomId);
        String b = uploadImage(owner, roomId);
        String c = uploadImage(owner, roomId);

        reorder(owner, roomId, List.of(c, a, b))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(c))
                .andExpect(jsonPath("$.data[1].id").value(a))
                .andExpect(jsonPath("$.data[2].id").value(b));

        mockMvc.perform(get(path(roomId)).header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(jsonPath("$.data[0].id").value(c))
                .andExpect(jsonPath("$.data[2].id").value(b));

        reorder(owner, roomId, List.of(a, b)).andExpect(status().isBadRequest());
        reorder(owner, roomId, List.of(a, a, b)).andExpect(status().isBadRequest());
    }

    @Test
    void imagesOfAnotherOrganization_areNotFound() throws Exception {
        TestSession orgA = registerOrganization();
        TestSession orgB = registerOrganization();
        String roomOfA = createRoom(orgA, defaultBranchId(orgA), "Secret Room", 6);
        String imageOfA = uploadImage(orgA, roomOfA);
        String authB = bearer(orgB.accessToken());

        mockMvc.perform(get(path(roomOfA)).header(HttpHeaders.AUTHORIZATION, authB))
                .andExpect(status().isNotFound());
        upload(orgB, roomOfA, pngFile()).andExpect(status().isNotFound());
        mockMvc.perform(patch(path(roomOfA) + "/" + imageOfA + "/primary")
                        .header(HttpHeaders.AUTHORIZATION, authB))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete(path(roomOfA) + "/" + imageOfA).header(HttpHeaders.AUTHORIZATION, authB))
                .andExpect(status().isNotFound());
    }

    @Test
    void imagesOfInactiveRoom_areHiddenFromNonAdmins() throws Exception {
        TestSession owner = registerOrganization();
        TestSession staff = createUserAndLogin(owner, "STAFF");
        String roomId = createRoom(owner, defaultBranchId(owner), "Closed Room", 6);
        uploadImage(owner, roomId);
        setRoomStatus(owner, roomId, "INACTIVE").andExpect(status().isOk());

        mockMvc.perform(get(path(roomId)).header(HttpHeaders.AUTHORIZATION, bearer(staff.accessToken())))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(path(roomId)).header(HttpHeaders.AUTHORIZATION, bearer(owner.accessToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    private String path(String roomId) {
        return "/api/v1/rooms/" + roomId + "/images";
    }

    private MockMultipartFile pngFile() {
        return new MockMultipartFile("file", "photo.png", "image/png", PNG_HEADER);
    }

    private ResultActions upload(TestSession actor, String roomId, MockMultipartFile file) throws Exception {
        return mockMvc.perform(multipart(path(roomId))
                .file(file)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken())));
    }

    private String uploadImage(TestSession actor, String roomId) throws Exception {
        String response = upload(actor, roomId, pngFile())
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data.id");
    }

    private ResultActions reorder(TestSession actor, String roomId, List<String> ids) throws Exception {
        String json = "{\"imageIds\":[\"" + String.join("\",\"", ids) + "\"]}";
        return mockMvc.perform(put(path(roomId) + "/order")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }
}