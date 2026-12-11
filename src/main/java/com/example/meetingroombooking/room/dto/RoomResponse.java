package com.example.meetingroombooking.room.dto;

import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.room.entity.MeetingRoom;

import java.time.Instant;
import java.util.UUID;

public record RoomResponse(
        UUID id,
        String roomName,
        UUID branchId,
        String branchName,
        String location,
        int capacity,
        String description,
        Status status,
        Instant createdAt) {

    public static RoomResponse from(MeetingRoom room) {
        return new RoomResponse(
                room.getId(),
                room.getRoomName(),
                room.getBranch().getId(),
                room.getBranch().getBranchName(),
                room.getLocation(),
                room.getCapacity(),
                room.getDescription(),
                room.getStatus(),
                room.getCreatedAt());
    }
}