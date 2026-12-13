package com.example.meetingroombooking.organization.controller;

import com.example.meetingroombooking.common.dto.ApiResult;
import com.example.meetingroombooking.common.dto.PageResponse;
import com.example.meetingroombooking.common.dto.StatusRequest;
import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.common.security.IsAdmin;
import com.example.meetingroombooking.organization.dto.BranchRequest;
import com.example.meetingroombooking.organization.dto.BranchResponse;
import com.example.meetingroombooking.organization.dto.CreateBranchRequest;
import com.example.meetingroombooking.organization.service.BranchService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/branches")
@RequiredArgsConstructor
public class BranchController {

    private final BranchService branchService;

    @GetMapping
    public ApiResult<PageResponse<BranchResponse>> list(
            @RequestParam(name = "status", required = false) Status status,
            @RequestParam(name = "q", required = false) String search,
            @PageableDefault(size = 20, sort = "branchName") Pageable pageable) {
        return ApiResult.ok(PageResponse.from(branchService.list(status, search, pageable)));
    }

    @GetMapping("/{id}")
    public ApiResult<BranchResponse> get(@PathVariable UUID id) {
        return ApiResult.ok(branchService.get(id));
    }

    @PostMapping
    @IsAdmin
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResult<BranchResponse> create(@Valid @RequestBody CreateBranchRequest request) {
        return ApiResult.ok("Branch created", branchService.create(request));
    }

    @PutMapping("/{id}")
    @IsAdmin
    public ApiResult<BranchResponse> update(@PathVariable UUID id, @Valid @RequestBody BranchRequest request) {
        return ApiResult.ok("Branch updated", branchService.update(id, request));
    }

    @PatchMapping("/{id}/status")
    @IsAdmin
    public ApiResult<BranchResponse> updateStatus(@PathVariable UUID id,
                                                  @Valid @RequestBody StatusRequest request) {
        return ApiResult.ok("Branch status updated", branchService.updateStatus(id, request.status()));
    }
}