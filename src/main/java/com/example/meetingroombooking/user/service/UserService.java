package com.example.meetingroombooking.user.service;

import com.example.meetingroombooking.auth.service.RefreshTokenService;
import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.common.exception.BadRequestException;
import com.example.meetingroombooking.common.exception.DuplicateResourceException;
import com.example.meetingroombooking.common.exception.ForbiddenException;
import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import com.example.meetingroombooking.common.exception.UnauthorizedException;
import com.example.meetingroombooking.common.security.AuthenticatedUser;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.common.util.PageableUtils;
import com.example.meetingroombooking.organization.entity.Branch;
import com.example.meetingroombooking.organization.repository.BranchRepository;
import com.example.meetingroombooking.organization.repository.OrganizationRepository;
import com.example.meetingroombooking.user.dto.ChangePasswordRequest;
import com.example.meetingroombooking.user.dto.CreateUserRequest;
import com.example.meetingroombooking.user.dto.UpdateUserRequest;
import com.example.meetingroombooking.user.dto.UpdateUserStatusRequest;
import com.example.meetingroombooking.user.dto.UserResponse;
import com.example.meetingroombooking.user.entity.Role;
import com.example.meetingroombooking.user.entity.User;
import com.example.meetingroombooking.user.repository.UserRepository;
import com.example.meetingroombooking.user.repository.UserSpecifications;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserService {

    private static final Set<String> SORTABLE_FIELDS = Set.of("createdAt", "name", "email", "role", "status");

    private final UserRepository userRepository;
    private final BranchRepository branchRepository;
    private final OrganizationRepository organizationRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;

    @Transactional(readOnly = true)
    public Page<UserResponse> list(Role role, Status status, String search, Pageable pageable) {
        PageableUtils.requireSortableBy(pageable, SORTABLE_FIELDS);
        UUID organizationId = SecurityUtils.currentOrganizationId();
        return userRepository
                .findAll(UserSpecifications.filter(organizationId, role, status, search), pageable)
                .map(UserResponse::from);
    }

    @Transactional(readOnly = true)
    public UserResponse get(UUID id) {
        UUID organizationId = SecurityUtils.currentOrganizationId();
        return userRepository.findByIdAndOrganizationId(id, organizationId)
                .map(UserResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
    }

    @Transactional
    public UserResponse create(CreateUserRequest request) {
        User actor = currentActor();
        UUID organizationId = SecurityUtils.currentOrganizationId();
        requireCanAssign(actor, request.role());

        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByOrganizationIdAndEmailIgnoreCase(organizationId, email)) {
            throw new DuplicateResourceException("Email '" + email + "' is already used in this organization");
        }

        User user = new User();
        user.setOrganization(organizationRepository.getReferenceById(organizationId));
        user.setBranch(resolveBranch(request.branchId(), organizationId));
        user.setName(request.name().trim());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(request.role());
        return UserResponse.from(userRepository.save(user));
    }

    @Transactional
    public UserResponse update(UUID id, UpdateUserRequest request) {
        User actor = currentActor();
        User target = findManageable(id, actor);
        requireCanAssign(actor, request.role());

        boolean roleChanged = target.getRole() != request.role();
        target.setName(request.name().trim());
        target.setRole(request.role());
        target.setBranch(resolveBranch(request.branchId(), SecurityUtils.currentOrganizationId()));

        if (roleChanged) {
            refreshTokenService.revokeAll(target.getId());
        }
        return UserResponse.from(target);
    }

    @Transactional
    public UserResponse updateStatus(UUID id, UpdateUserStatusRequest request) {
        User actor = currentActor();
        User target = findManageable(id, actor);

        target.setStatus(request.status());
        if (request.status() == Status.INACTIVE) {
            refreshTokenService.revokeAll(target.getId());
        }
        return UserResponse.from(target);
    }

    @Transactional
    public void changePassword(ChangePasswordRequest request) {
        User user = currentActor();
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        refreshTokenService.revokeAll(user.getId());
    }

    // The actor's role and status come from the database, not from the (possibly stale) token.
    private User currentActor() {
        AuthenticatedUser principal = SecurityUtils.currentUser();
        return userRepository.findByIdAndOrganizationId(principal.userId(), principal.organizationId())
                .filter(found -> found.getStatus() == Status.ACTIVE)
                .orElseThrow(() -> new UnauthorizedException("User no longer exists or is inactive"));
    }

    private User findManageable(UUID id, User actor) {
        User target = userRepository.findByIdAndOrganizationId(id, SecurityUtils.currentOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
        if (target.getId().equals(actor.getId())) {
            throw new ForbiddenException("You cannot modify your own account here");
        }
        if (!actor.getRole().outranks(target.getRole())) {
            throw new ForbiddenException("You cannot manage a user with an equal or higher role");
        }
        return target;
    }

    private void requireCanAssign(User actor, Role requested) {
        if (!actor.getRole().outranks(requested)) {
            throw new ForbiddenException("You cannot assign the role " + requested);
        }
    }

    private Branch resolveBranch(UUID branchId, UUID organizationId) {
        if (branchId == null) {
            return null;
        }
        Branch branch = branchRepository.findByIdAndOrganizationId(branchId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch", branchId));
        if (branch.getStatus() != Status.ACTIVE) {
            throw new BadRequestException("Branch is inactive");
        }
        return branch;
    }
}