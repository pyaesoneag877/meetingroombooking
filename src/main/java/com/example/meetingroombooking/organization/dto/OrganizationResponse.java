package com.example.meetingroombooking.organization.dto;

import com.example.meetingroombooking.common.enums.ResourceType;
import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.organization.entity.Organization;

import java.util.UUID;

public record OrganizationResponse(
        UUID id,
        ResourceType resourceType,
        String organizationName,
        String slug,
        String timeZone,
        Status status) {

    public static OrganizationResponse from(Organization organization) {
        return new OrganizationResponse(
                organization.getId(),
                organization.getResourceType(),
                organization.getOrganizationName(),
                organization.getSlug(),
                organization.getTimeZone(),
                organization.getStatus());
    }
}