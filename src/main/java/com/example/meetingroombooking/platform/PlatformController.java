package com.example.meetingroombooking.platform;

import com.example.meetingroombooking.auth.dto.RegisterOrganizationRequest;
import com.example.meetingroombooking.common.dto.ApiResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** For the developer only: the platform key is checked by {@link PlatformKeyInterceptor} before anything else. */
@RestController
@RequestMapping("/api/v1/platform")
@RequiredArgsConstructor
public class PlatformController {

    private final PlatformOrganizationService service;

    @PostMapping("/organizations")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResult<ProvisionedOrganizationResponse> createOrganization(
            @Valid @RequestBody RegisterOrganizationRequest request) {
        return ApiResult.ok("Organization created", service.create(request));
    }
}