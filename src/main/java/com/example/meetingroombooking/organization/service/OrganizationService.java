package com.example.meetingroombooking.organization.service;

import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.common.util.TimeZoneUtils;
import com.example.meetingroombooking.organization.dto.OrganizationResponse;
import com.example.meetingroombooking.organization.dto.UpdateOrganizationRequest;
import com.example.meetingroombooking.organization.entity.Organization;
import com.example.meetingroombooking.organization.repository.OrganizationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrganizationService {

    private final OrganizationRepository organizationRepository;

    @Transactional(readOnly = true)
    public OrganizationResponse getCurrent() {
        return OrganizationResponse.from(findCurrent());
    }

    @Transactional
    public OrganizationResponse updateCurrent(UpdateOrganizationRequest request) {
        Organization organization = findCurrent();
        organization.setOrganizationName(request.organizationName().trim());
        organization.setTimeZone(TimeZoneUtils.normalize(request.timeZone()));
        return OrganizationResponse.from(organization);
    }

    private Organization findCurrent() {
        UUID organizationId = SecurityUtils.currentOrganizationId();
        return organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization", organizationId));
    }
}