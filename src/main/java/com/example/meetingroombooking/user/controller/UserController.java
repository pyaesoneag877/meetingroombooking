package com.example.meetingroombooking.user.controller;

import com.example.meetingroombooking.common.dto.ApiResult;
import com.example.meetingroombooking.common.dto.PageResponse;
import com.example.meetingroombooking.common.security.IsAdmin;
import com.example.meetingroombooking.user.dto.UserResponse;
import com.example.meetingroombooking.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping
    @IsAdmin
    public ApiResult<PageResponse<UserResponse>> list(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResult.ok(PageResponse.from(userService.list(pageable)));
    }

    @GetMapping("/{id}")
    @IsAdmin
    public ApiResult<UserResponse> get(@PathVariable UUID id) {
        return ApiResult.ok(userService.get(id));
    }
}