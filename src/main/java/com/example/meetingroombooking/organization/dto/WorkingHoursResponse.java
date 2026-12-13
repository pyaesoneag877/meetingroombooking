package com.example.meetingroombooking.organization.dto;

import java.util.List;
import java.util.UUID;

public record WorkingHoursResponse(UUID branchId, List<WorkingDayResponse> days) {
}