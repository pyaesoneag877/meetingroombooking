package com.example.meetingroombooking.organization.controller;

import com.example.meetingroombooking.common.dto.ApiResult;
import com.example.meetingroombooking.common.security.IsOwner;
import com.example.meetingroombooking.organization.dto.OrganizationResponse;
import com.example.meetingroombooking.organization.dto.UpdateOrganizationRequest;
import com.example.meetingroombooking.organization.service.OrganizationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/organization")
@RequiredArgsConstructor
public class OrganizationController {

    private final OrganizationService organizationService;

    @GetMapping
    public ApiResult<OrganizationResponse> getCurrent() {
        return ApiResult.ok(organizationService.getCurrent());
    }

    @PutMapping
    @IsOwner
    public ApiResult<OrganizationResponse> update(@Valid @RequestBody UpdateOrganizationRequest request) {
        return ApiResult.ok("Organization updated", organizationService.updateCurrent(request));
    }
}