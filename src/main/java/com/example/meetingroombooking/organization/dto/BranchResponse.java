package com.example.meetingroombooking.organization.dto;

import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.organization.entity.Branch;

import java.time.Instant;
import java.util.UUID;

public record BranchResponse(UUID id, String branchName, Status status, Instant createdAt) {

    public static BranchResponse from(Branch branch) {
        return new BranchResponse(branch.getId(), branch.getBranchName(), branch.getStatus(), branch.getCreatedAt());
    }
}