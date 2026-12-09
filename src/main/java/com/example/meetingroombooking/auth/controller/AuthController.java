package com.example.meetingroombooking.auth.controller;

import com.example.meetingroombooking.auth.dto.AuthUserResponse;
import com.example.meetingroombooking.auth.dto.LoginRequest;
import com.example.meetingroombooking.auth.dto.LoginResponse;
import com.example.meetingroombooking.auth.service.AuthService;
import com.example.meetingroombooking.common.dto.ApiResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public ApiResult<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResult.ok("Login successful", authService.login(request));
    }

    @GetMapping("/me")
    public ApiResult<AuthUserResponse> me() {
        return ApiResult.ok(authService.currentUser());
    }
}