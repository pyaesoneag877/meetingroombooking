package com.example.meetingroombooking.auth.service;

import com.example.meetingroombooking.auth.dto.*;
import com.example.meetingroombooking.common.enums.ResourceType;
import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.common.exception.BadRequestException;
import com.example.meetingroombooking.common.exception.DuplicateResourceException;
import com.example.meetingroombooking.common.exception.UnauthorizedException;
import com.example.meetingroombooking.common.security.AuthenticatedUser;
import com.example.meetingroombooking.common.security.JwtService;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.organization.entity.Branch;
import com.example.meetingroombooking.organization.entity.Organization;
import com.example.meetingroombooking.organization.repository.BranchRepository;
import com.example.meetingroombooking.organization.repository.OrganizationRepository;
import com.example.meetingroombooking.user.entity.Role;
import com.example.meetingroombooking.user.entity.User;
import com.example.meetingroombooking.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    @Transactional
    public AuthResponse login(LoginRequest request) {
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

        return buildAuthResponse(user);
    }

    @Transactional(readOnly = true)
    public AuthUserResponse currentUser() {
        AuthenticatedUser principal = SecurityUtils.currentUser();
        User user = userRepository.findByIdAndOrganizationId(principal.userId(), principal.organizationId())
                .filter(found -> found.getStatus() == Status.ACTIVE)
                .orElseThrow(() -> new UnauthorizedException("User no longer exists or is inactive"));
        return AuthUserResponse.from(user);
    }

    @Transactional
    public AuthResponse register(RegisterOrganizationRequest request) {
        String slug = request.slug().trim().toLowerCase(Locale.ROOT);
        if (organizationRepository.existsBySlug(slug)) {
            throw new DuplicateResourceException("Organization slug '" + slug + "' is already taken");
        }

        Organization organization = new Organization();
        organization.setResourceType(
                request.resourceType() != null ? request.resourceType() : ResourceType.MEETING_ROOM);
        organization.setOrganizationName(request.organizationName().trim());
        organization.setSlug(slug);
        organization.setTimeZone(resolveTimeZone(request.timeZone()));
        organization = organizationRepository.save(organization);

        Branch branch = new Branch();
        branch.setBranchName("Head Office");
        branch.setOrganization(organization);
        branch = branchRepository.save(branch);

        User owner = new User();
        owner.setOrganization(organization);
        owner.setBranch(branch);
        owner.setName(request.ownerName().trim());
        owner.setEmail(request.email().trim().toLowerCase(Locale.ROOT));
        owner.setPasswordHash(passwordEncoder.encode(request.password()));
        owner.setRole(Role.OWNER);
        owner = userRepository.save(owner);

        return buildAuthResponse(owner);
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthResponse refresh(RefreshTokenRequest request) {
        RefreshTokenService.RotatedToken rotated = refreshTokenService.rotate(request.refreshToken());
        User user = rotated.user();

        if (user.getStatus() != Status.ACTIVE || user.getOrganization().getStatus() != Status.ACTIVE) {
            refreshTokenService.revokeAll(user.getId());
            throw new UnauthorizedException("Account is inactive");
        }

        JwtService.AccessToken accessToken = jwtService.createAccessToken(user);
        return new AuthResponse(accessToken.value(), rotated.rawToken(), "Bearer",
                accessToken.expiresAt(), AuthUserResponse.from(user));
    }

    public void logout(RefreshTokenRequest request) {
        refreshTokenService.revoke(request.refreshToken());
    }

    public void logoutAll() {
        refreshTokenService.revokeAll(SecurityUtils.currentUser().userId());
    }

    private AuthResponse buildAuthResponse(User user) {
        JwtService.AccessToken accessToken = jwtService.createAccessToken(user);
        String refreshToken = refreshTokenService.issue(user);
        return new AuthResponse(accessToken.value(), refreshToken, "Bearer",
                accessToken.expiresAt(), AuthUserResponse.from(user));
    }

    private String resolveTimeZone(String requested) {
        if (requested == null || requested.isBlank()) {
            return "UTC";
        }
        String zone = requested.trim();
        if (!ZoneId.getAvailableZoneIds().contains(zone)) {
            throw new BadRequestException("Invalid time zone: " + zone);
        }
        return zone;
    }
}