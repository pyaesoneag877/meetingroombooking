package com.example.meetingroombooking.common.dto;

import com.example.meetingroombooking.common.enums.Status;
import jakarta.validation.constraints.NotNull;

public record StatusRequest(@NotNull(message = "status is required") Status status) {
}