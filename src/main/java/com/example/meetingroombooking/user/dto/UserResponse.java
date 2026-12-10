package com.example.meetingroombooking.user.dto;

import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.user.entity.Role;
import com.example.meetingroombooking.user.entity.User;

import java.time.Instant;
import java.util.UUID;

public record UserResponse(
        UUID id,
        String name,
        String email,
        Role role,
        Status status,
        UUID branchId,
        Instant createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getStatus(),
                user.getBranch() != null ? user.getBranch().getId() : null,
                user.getCreatedAt());
    }
}