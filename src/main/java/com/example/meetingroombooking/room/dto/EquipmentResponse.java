package com.example.meetingroombooking.room.dto;

import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.room.entity.MeetingRoomEquipment;

import java.time.Instant;
import java.util.UUID;

public record EquipmentResponse(
        UUID id,
        UUID roomId,
        String equipmentName,
        int quantity,
        String icon,
        Status status,
        Instant createdAt) {

    public static EquipmentResponse from(MeetingRoomEquipment equipment) {
        return new EquipmentResponse(
                equipment.getId(),
                equipment.getMeetingRoom().getId(),
                equipment.getEquipmentName(),
                equipment.getQuantity(),
                equipment.getIcon(),
                equipment.getStatus(),
                equipment.getCreatedAt());
    }
}