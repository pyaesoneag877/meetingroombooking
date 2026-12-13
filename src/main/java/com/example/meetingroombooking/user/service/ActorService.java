package com.example.meetingroombooking.user.service;

import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.common.exception.ForbiddenException;
import com.example.meetingroombooking.common.exception.UnauthorizedException;
import com.example.meetingroombooking.common.security.AuthenticatedUser;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.user.entity.User;
import com.example.meetingroombooking.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Loads the caller from the database: role and status come from there, never from the (possibly stale) token. */
@Service
@RequiredArgsConstructor
public class ActorService {

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public User requireActiveUser() {
        AuthenticatedUser principal = SecurityUtils.currentUser();
        return userRepository.findByIdAndOrganizationId(principal.userId(), principal.organizationId())
                .filter(found -> found.getStatus() == Status.ACTIVE)
                .orElseThrow(() -> new UnauthorizedException("User no longer exists or is inactive"));
    }

    @Transactional(readOnly = true)
    public User requireActiveAdmin() {
        User user = requireActiveUser();
        if (!user.getRole().isAdmin()) {
            throw new ForbiddenException("You do not have permission to perform this action");
        }
        return user;
    }
}