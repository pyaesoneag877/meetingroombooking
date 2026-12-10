package com.example.meetingroombooking.common.security;

import com.example.meetingroombooking.common.exception.UnauthorizedException;
import com.example.meetingroombooking.user.entity.Role;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.UUID;

public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static AuthenticatedUser currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {
            Jwt jwt = jwtAuthentication.getToken();
            return new AuthenticatedUser(
                    UUID.fromString(jwt.getSubject()),
                    UUID.fromString(jwt.getClaimAsString("org")),
                    Role.valueOf(jwt.getClaimAsString("role")),
                    jwt.getClaimAsString("email"));
        }
        throw new UnauthorizedException("Authentication is required");
    }

    public static UUID currentOrganizationId() {
        return currentUser().organizationId();
    }
}