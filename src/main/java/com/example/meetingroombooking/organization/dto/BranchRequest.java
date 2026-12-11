package com.example.meetingroombooking.organization.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BranchRequest(
        @NotBlank(message = "branchName is required")
        @Size(max = 150, message = "branchName must be at most 150 characters")
        String branchName) {
}