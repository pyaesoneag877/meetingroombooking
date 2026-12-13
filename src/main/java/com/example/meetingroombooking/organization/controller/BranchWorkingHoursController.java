package com.example.meetingroombooking.organization.controller;

import com.example.meetingroombooking.common.dto.ApiResult;
import com.example.meetingroombooking.common.security.IsAdmin;
import com.example.meetingroombooking.organization.dto.WorkingHoursRequest;
import com.example.meetingroombooking.organization.dto.WorkingHoursResponse;
import com.example.meetingroombooking.organization.service.BranchWorkingHoursService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/branches/{branchId}/working-hours")
@RequiredArgsConstructor
public class BranchWorkingHoursController {

    private final BranchWorkingHoursService workingHoursService;

    @GetMapping
    public ApiResult<WorkingHoursResponse> get(@PathVariable UUID branchId) {
        return ApiResult.ok(workingHoursService.get(branchId));
    }

    @PutMapping
    @IsAdmin
    public ApiResult<WorkingHoursResponse> replace(@PathVariable UUID branchId,
                                                   @Valid @RequestBody WorkingHoursRequest request) {
        return ApiResult.ok("Working hours saved", workingHoursService.replace(branchId, request));
    }
}