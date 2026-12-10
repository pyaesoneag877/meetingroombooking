package com.example.meetingroombooking.organization.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateOrganizationRequest(
        @NotBlank(message = "organizationName is required")
        @Size(max = 150, message = "organizationName must be at most 150 characters")
        String organizationName,

        @NotBlank(message = "timeZone is required")
        String timeZone) {
}