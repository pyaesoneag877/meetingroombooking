package com.example.meetingroombooking.auth.dto;

import com.example.meetingroombooking.common.enums.ResourceType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterOrganizationRequest(
        @NotBlank(message = "organizationName is required")
        @Size(max = 150, message = "organizationName must be at most 150 characters")
        String organizationName,

        @NotBlank(message = "slug is required")
        @Size(min = 3, max = 100, message = "slug must be 3-100 characters")
        @Pattern(regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$",
                message = "slug may contain lowercase letters, digits and single hyphens only")
        String slug,

        String timeZone,

        ResourceType resourceType,

        @NotBlank(message = "ownerName is required")
        @Size(max = 150, message = "ownerName must be at most 150 characters")
        String ownerName,

        @NotBlank(message = "email is required")
        @Email(message = "email is invalid")
        @Size(max = 255, message = "email must be at most 255 characters")
        String email,

        @NotBlank(message = "password is required")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,72}$",
                message = "password must be 8-72 characters and contain a letter and a digit")
        String password) {
}