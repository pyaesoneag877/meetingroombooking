package com.example.meetingroombooking.room.controller;

import com.example.meetingroombooking.common.dto.ApiResult;
import com.example.meetingroombooking.common.dto.StatusRequest;
import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.common.security.IsAdmin;
import com.example.meetingroombooking.room.dto.EquipmentRequest;
import com.example.meetingroombooking.room.dto.EquipmentResponse;
import com.example.meetingroombooking.room.service.MeetingRoomEquipmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rooms/{roomId}/equipments")
@RequiredArgsConstructor
public class MeetingRoomEquipmentController {

    private final MeetingRoomEquipmentService equipmentService;

    @GetMapping
    public ApiResult<List<EquipmentResponse>> list(
            @PathVariable UUID roomId,
            @RequestParam(name = "status", required = false) Status status) {
        return ApiResult.ok(equipmentService.list(roomId, status));
    }

    @GetMapping("/{id}")
    public ApiResult<EquipmentResponse> get(@PathVariable UUID roomId, @PathVariable UUID id) {
        return ApiResult.ok(equipmentService.get(roomId, id));
    }

    @PostMapping
    @IsAdmin
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResult<EquipmentResponse> create(@PathVariable UUID roomId,
                                               @Valid @RequestBody EquipmentRequest request) {
        return ApiResult.ok("Equipment created", equipmentService.create(roomId, request));
    }

    @PutMapping("/{id}")
    @IsAdmin
    public ApiResult<EquipmentResponse> update(@PathVariable UUID roomId, @PathVariable UUID id,
                                               @Valid @RequestBody EquipmentRequest request) {
        return ApiResult.ok("Equipment updated", equipmentService.update(roomId, id, request));
    }

    @PatchMapping("/{id}/status")
    @IsAdmin
    public ApiResult<EquipmentResponse> updateStatus(@PathVariable UUID roomId, @PathVariable UUID id,
                                                     @Valid @RequestBody StatusRequest request) {
        return ApiResult.ok("Equipment status updated",
                equipmentService.updateStatus(roomId, id, request.status()));
    }
}