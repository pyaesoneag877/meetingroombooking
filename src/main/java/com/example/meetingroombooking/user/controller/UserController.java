package com.example.meetingroombooking.user.controller;

import com.example.meetingroombooking.common.dto.ApiResult;
import com.example.meetingroombooking.common.dto.PageResponse;
import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.common.security.IsAdmin;
import com.example.meetingroombooking.user.dto.*;
import com.example.meetingroombooking.user.entity.Role;
import com.example.meetingroombooking.user.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping
    @IsAdmin
    public ApiResult<PageResponse<UserResponse>> list(
            @RequestParam(name = "role", required = false) Role role,
            @RequestParam(name = "status", required = false) Status status,
            @RequestParam(name = "q", required = false) String search,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResult.ok(PageResponse.from(userService.list(role, status, search, pageable)));
    }

    @GetMapping("/{id}")
    @IsAdmin
    public ApiResult<UserResponse> get(@PathVariable UUID id) {
        return ApiResult.ok(userService.get(id));
    }

    @PostMapping
    @IsAdmin
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResult<UserResponse> create(@Valid @RequestBody CreateUserRequest request) {
        return ApiResult.ok("User created", userService.create(request));
    }

    @PutMapping("/{id}")
    @IsAdmin
    public ApiResult<UserResponse> update(@PathVariable UUID id, @Valid @RequestBody UpdateUserRequest request) {
        return ApiResult.ok("User updated", userService.update(id, request));
    }

    @PatchMapping("/{id}/status")
    @IsAdmin
    public ApiResult<UserResponse> updateStatus(@PathVariable UUID id,
                                                @Valid @RequestBody UpdateUserStatusRequest request) {
        return ApiResult.ok("User status updated", userService.updateStatus(id, request));
    }

    @PostMapping("/me/password")
    public ApiResult<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(request);
        return ApiResult.message("Password changed");
    }
}