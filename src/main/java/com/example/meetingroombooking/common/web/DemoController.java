package com.example.meetingroombooking.common.web;

import com.example.meetingroombooking.common.dto.ApiResult;
import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/demo")
public class DemoController {

    @GetMapping("/ok")
    public ApiResult<Map<String, String>> ok() {
        return ApiResult.ok(Map.of("hello", "world"));
    }

    @GetMapping("/not-found")
    public ApiResult<Void> notFound() {
        throw new ResourceNotFoundException("Room", UUID.randomUUID());
    }

    @GetMapping("/boom")
    public ApiResult<Void> boom() {
        throw new IllegalStateException("boom");
    }

    @PostMapping("/validate")
    public ApiResult<DemoRequest> validate(@Valid @RequestBody DemoRequest request) {
        return ApiResult.ok("Valid", request);
    }

    public record DemoRequest(
            @NotBlank(message = "name is required") String name,
            @NotBlank(message = "email is required") @Email(message = "email is invalid") String email,
            @Min(value = 1, message = "capacity must be at least 1") Integer capacity) {
    }
}