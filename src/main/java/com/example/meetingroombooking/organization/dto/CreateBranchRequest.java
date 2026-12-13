package com.example.meetingroombooking.organization.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateBranchRequest(
        @NotBlank(message = "branchName is required")
        @Size(max = 150, message = "branchName must be at most 150 characters")
        String branchName,

        // optional: when omitted the default week (Mon-Fri 09:00-18:00) is used
        @Valid
        WorkingHoursRequest workingHours) {
}