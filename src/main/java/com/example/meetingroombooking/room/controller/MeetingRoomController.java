package com.example.meetingroombooking.room.controller;

import com.example.meetingroombooking.common.dto.ApiResult;
import com.example.meetingroombooking.common.dto.PageResponse;
import com.example.meetingroombooking.common.dto.StatusRequest;
import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.common.security.IsAdmin;
import com.example.meetingroombooking.room.dto.RoomRequest;
import com.example.meetingroombooking.room.dto.RoomResponse;
import com.example.meetingroombooking.room.dto.RoomSummaryResponse;
import com.example.meetingroombooking.room.service.MeetingRoomService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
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

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rooms")
@RequiredArgsConstructor
public class MeetingRoomController {

    private final MeetingRoomService roomService;

    @GetMapping
    public ApiResult<PageResponse<RoomSummaryResponse>> list(
            @RequestParam(name = "branchId", required = false) UUID branchId,
            @RequestParam(name = "status", required = false) Status status,
            @RequestParam(name = "minCapacity", required = false) Integer minCapacity,
            @RequestParam(name = "q", required = false) String search,
            @RequestParam(name = "equipment", required = false) List<String> equipment,
            @RequestParam(name = "availableFrom", required = false) Instant availableFrom,
            @RequestParam(name = "availableTo", required = false) Instant availableTo,
            @PageableDefault(size = 20, sort = "roomName") Pageable pageable) {
        return ApiResult.ok(PageResponse.from(roomService.list(
                branchId, status, minCapacity, search, equipment, availableFrom, availableTo, pageable)));
    }

    @GetMapping("/{id}")
    public ApiResult<RoomResponse> get(@PathVariable UUID id) {
        return ApiResult.ok(roomService.get(id));
    }

    @PostMapping
    @IsAdmin
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResult<RoomResponse> create(@Valid @RequestBody RoomRequest request) {
        return ApiResult.ok("Room created", roomService.create(request));
    }

    @PutMapping("/{id}")
    @IsAdmin
    public ApiResult<RoomResponse> update(@PathVariable UUID id, @Valid @RequestBody RoomRequest request) {
        return ApiResult.ok("Room updated", roomService.update(id, request));
    }

    @PatchMapping("/{id}/status")
    @IsAdmin
    public ApiResult<RoomResponse> updateStatus(@PathVariable UUID id, @Valid @RequestBody StatusRequest request) {
        return ApiResult.ok("Room status updated", roomService.updateStatus(id, request.status()));
    }
}