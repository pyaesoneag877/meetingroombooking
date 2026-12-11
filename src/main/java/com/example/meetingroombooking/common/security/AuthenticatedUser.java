package com.example.meetingroombooking.common.security;

import com.example.meetingroombooking.user.entity.Role;

import java.util.UUID;

public record AuthenticatedUser(
        UUID userId,
        UUID organizationId,
        Role role,
        String email) {

    public boolean isAdmin() {
        return role == Role.OWNER || role == Role.ADMIN;
    }
}