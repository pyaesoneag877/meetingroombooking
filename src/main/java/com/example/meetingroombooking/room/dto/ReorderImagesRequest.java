package com.example.meetingroombooking.room.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record ReorderImagesRequest(
        @NotNull(message = "imageIds is required")
        @NotEmpty(message = "imageIds must not be empty")
        List<UUID> imageIds) {
}