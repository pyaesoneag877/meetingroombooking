package com.example.meetingroombooking.auth.service;

import com.example.meetingroombooking.auth.dto.AuthUserResponse;
import com.example.meetingroombooking.auth.dto.LoginRequest;
import com.example.meetingroombooking.auth.dto.LoginResponse;
import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.common.exception.UnauthorizedException;
import com.example.meetingroombooking.common.security.AuthenticatedUser;
import com.example.meetingroombooking.common.security.JwtService;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.user.entity.User;
import com.example.meetingroombooking.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String slug = request.organizationSlug().trim().toLowerCase(Locale.ROOT);
        User user = userRepository
                .findByOrganization_SlugAndEmailIgnoreCase(slug, request.email().trim())
                .orElseThrow(() -> new UnauthorizedException("Invalid credentials"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid credentials");
        }
        if (user.getStatus() != Status.ACTIVE || user.getOrganization().getStatus() != Status.ACTIVE) {
            throw new UnauthorizedException("Account is inactive");
        }

        JwtService.AccessToken token = jwtService.createAccessToken(user);
        return new LoginResponse(token.value(), "Bearer", token.expiresAt(), AuthUserResponse.from(user));
    }

    @Transactional(readOnly = true)
    public AuthUserResponse currentUser() {
        AuthenticatedUser principal = SecurityUtils.currentUser();
        User user = userRepository.findByIdAndOrganizationId(principal.userId(), principal.organizationId())
                .filter(found -> found.getStatus() == Status.ACTIVE)
                .orElseThrow(() -> new UnauthorizedException("User no longer exists or is inactive"));
        return AuthUserResponse.from(user);
    }
}