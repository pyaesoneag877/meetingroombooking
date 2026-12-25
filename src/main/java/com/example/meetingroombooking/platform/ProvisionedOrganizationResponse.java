package com.example.meetingroombooking.platform;

import java.util.UUID;

public record ProvisionedOrganizationResponse(
        UUID organizationId,
        String slug,
        String organizationName,
        String timeZone,
        UUID ownerId,
        String ownerName,
        String ownerEmail) {
}