package com.example.meetingroombooking.auth.dto;

import com.example.meetingroombooking.user.entity.Role;
import com.example.meetingroombooking.user.entity.User;

import java.util.UUID;

public record AuthUserResponse(UUID id, String name, String email, Role role, UUID organizationId) {

    public static AuthUserResponse from(User user) {
        return new AuthUserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getOrganization().getId());
    }
}