package com.example.meetingroombooking.room.dto;

import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.room.entity.MeetingRoom;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RoomSummaryResponse(
        UUID id,
        String roomName,
        UUID branchId,
        String branchName,
        String location,
        int capacity,
        Status status,
        String primaryImageUrl,
        List<String> equipmentIcons,
        Instant createdAt) {

    public static RoomSummaryResponse from(MeetingRoom room, String primaryImageUrl,
                                           List<String> equipmentIcons) {
        return new RoomSummaryResponse(
                room.getId(),
                room.getRoomName(),
                room.getBranch().getId(),
                room.getBranch().getBranchName(),
                room.getLocation(),
                room.getCapacity(),
                room.getStatus(),
                primaryImageUrl,
                equipmentIcons,
                room.getCreatedAt());
    }
}