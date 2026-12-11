package com.example.meetingroombooking.room.dto;

import jakarta.validation.constraints.*;

public record EquipmentRequest(
        @NotBlank(message = "equipmentName is required")
        @Size(max = 150, message = "equipmentName must be at most 150 characters")
        String equipmentName,

        @NotNull(message = "quantity is required")
        @Min(value = 1, message = "quantity must be at least 1")
        @Max(value = 1000, message = "quantity must be at most 1000")
        Integer quantity,

        @Size(max = 50, message = "icon must be at most 50 characters")
        @Pattern(regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$",
                message = "icon must be lowercase letters, digits and single hyphens only")
        String icon) {
}