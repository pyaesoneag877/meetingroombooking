package com.example.meetingroombooking.room.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record RoomRequest(
        @NotBlank(message = "roomName is required")
        @Size(max = 150, message = "roomName must be at most 150 characters")
        String roomName,

        @NotNull(message = "branchId is required")
        UUID branchId,

        @Size(max = 255, message = "location must be at most 255 characters")
        String location,

        @NotNull(message = "capacity is required")
        @Min(value = 1, message = "capacity must be at least 1")
        @Max(value = 1000, message = "capacity must be at most 1000")
        Integer capacity,

        @Size(max = 2000, message = "description must be at most 2000 characters")
        String description) {
}