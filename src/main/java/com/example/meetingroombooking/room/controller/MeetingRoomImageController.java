package com.example.meetingroombooking.room.controller;

import com.example.meetingroombooking.common.dto.ApiResult;
import com.example.meetingroombooking.common.security.IsAdmin;
import com.example.meetingroombooking.room.dto.ImageResponse;
import com.example.meetingroombooking.room.dto.ReorderImagesRequest;
import com.example.meetingroombooking.room.service.MeetingRoomImageService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rooms/{roomId}/images")
@RequiredArgsConstructor
public class MeetingRoomImageController {

    private final MeetingRoomImageService imageService;

    @GetMapping
    public ApiResult<List<ImageResponse>> list(@PathVariable UUID roomId) {
        return ApiResult.ok(imageService.list(roomId));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @IsAdmin
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResult<ImageResponse> upload(@PathVariable UUID roomId,
                                           @RequestParam("file") MultipartFile file) {
        return ApiResult.ok("Image uploaded", imageService.upload(roomId, file));
    }

    @PatchMapping("/{imageId}/primary")
    @IsAdmin
    public ApiResult<ImageResponse> setPrimary(@PathVariable UUID roomId, @PathVariable UUID imageId) {
        return ApiResult.ok("Primary image updated", imageService.setPrimary(roomId, imageId));
    }

    @PutMapping("/order")
    @IsAdmin
    public ApiResult<List<ImageResponse>> reorder(@PathVariable UUID roomId,
                                                  @Valid @RequestBody ReorderImagesRequest request) {
        return ApiResult.ok("Images reordered", imageService.reorder(roomId, request.imageIds()));
    }

    @DeleteMapping("/{imageId}")
    @IsAdmin
    public ApiResult<Void> delete(@PathVariable UUID roomId, @PathVariable UUID imageId) {
        imageService.delete(roomId, imageId);
        return ApiResult.message("Image deleted");
    }
}