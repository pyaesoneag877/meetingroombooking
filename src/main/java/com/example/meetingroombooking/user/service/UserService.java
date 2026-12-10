package com.example.meetingroombooking.user.service;

import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.user.dto.UserResponse;
import com.example.meetingroombooking.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public Page<UserResponse> list(Pageable pageable) {
        UUID organizationId = SecurityUtils.currentOrganizationId();
        return userRepository.findByOrganizationId(organizationId, pageable).map(UserResponse::from);
    }

    @Transactional(readOnly = true)
    public UserResponse get(UUID id) {
        UUID organizationId = SecurityUtils.currentOrganizationId();
        return userRepository.findByIdAndOrganizationId(id, organizationId)
                .map(UserResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
    }
}