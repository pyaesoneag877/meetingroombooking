package com.example.meetingroombooking.platform;

import com.example.meetingroombooking.auth.dto.AuthResponse;
import com.example.meetingroombooking.auth.dto.AuthUserResponse;
import com.example.meetingroombooking.auth.dto.RegisterOrganizationRequest;
import com.example.meetingroombooking.auth.service.AuthService;
import com.example.meetingroombooking.organization.entity.Organization;
import com.example.meetingroombooking.organization.repository.OrganizationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PlatformOrganizationService {

    private final AuthService authService;
    private final OrganizationRepository organizationRepository;

    /**
     * Creates an organization with its head office and its owner. The tokens produced along the way are
     * dropped: nobody holds them, and the owner signs in with the password the developer hands over.
     */
    @Transactional
    public ProvisionedOrganizationResponse create(RegisterOrganizationRequest request) {
        AuthResponse created = authService.register(request);
        AuthUserResponse owner = created.user();
        Organization organization = organizationRepository.findById(owner.organizationId())
                .orElseThrow(() -> new IllegalStateException("The organization that was just created is missing"));
        return new ProvisionedOrganizationResponse(
                organization.getId(),
                organization.getSlug(),
                organization.getOrganizationName(),
                organization.getTimeZone(),
                owner.id(),
                owner.name(),
                owner.email());
    }
}