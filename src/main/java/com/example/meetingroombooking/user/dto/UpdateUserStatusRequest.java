package com.example.meetingroombooking.user.dto;

import com.example.meetingroombooking.common.enums.Status;
import jakarta.validation.constraints.NotNull;

public record UpdateUserStatusRequest(@NotNull(message = "status is required") Status status) {
}