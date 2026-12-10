package com.example.meetingroombooking.auth.controller;

import com.example.meetingroombooking.auth.dto.AuthUserResponse;
import com.example.meetingroombooking.auth.dto.LoginRequest;
import com.example.meetingroombooking.auth.service.AuthService;
import com.example.meetingroombooking.common.dto.ApiResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.example.meetingroombooking.auth.dto.AuthResponse;
import com.example.meetingroombooking.auth.dto.RefreshTokenRequest;
import com.example.meetingroombooking.auth.dto.RegisterOrganizationRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public ApiResult<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResult.ok("Login successful", authService.login(request));
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResult<AuthResponse> register(@Valid @RequestBody RegisterOrganizationRequest request) {
        return ApiResult.ok("Organization registered", authService.register(request));
    }

    @PostMapping("/refresh")
    public ApiResult<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ApiResult.ok("Token refreshed", authService.refresh(request));
    }

    @PostMapping("/logout")
    public ApiResult<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request);
        return ApiResult.message("Logged out");
    }

    @PostMapping("/logout-all")
    public ApiResult<Void> logoutAll() {
        authService.logoutAll();
        return ApiResult.message("Logged out from all devices");
    }

    @GetMapping("/me")
    public ApiResult<AuthUserResponse> me() {
        return ApiResult.ok(authService.currentUser());
    }
}