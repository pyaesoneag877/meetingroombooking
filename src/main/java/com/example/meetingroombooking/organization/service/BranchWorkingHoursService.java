package com.example.meetingroombooking.organization.service;

import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.common.exception.BadRequestException;
import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import com.example.meetingroombooking.common.security.AuthenticatedUser;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.organization.dto.WorkingDayRequest;
import com.example.meetingroombooking.organization.dto.WorkingDayResponse;
import com.example.meetingroombooking.organization.dto.WorkingHoursRequest;
import com.example.meetingroombooking.organization.dto.WorkingHoursResponse;
import com.example.meetingroombooking.organization.entity.Branch;
import com.example.meetingroombooking.organization.entity.BranchWorkingHours;
import com.example.meetingroombooking.organization.repository.BranchRepository;
import com.example.meetingroombooking.organization.repository.BranchWorkingHoursRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.time.LocalTime;
import java.util.Arrays;

@Service
@RequiredArgsConstructor
public class BranchWorkingHoursService {

    private final BranchWorkingHoursRepository workingHoursRepository;
    private final BranchRepository branchRepository;
    private static final LocalTime DEFAULT_OPEN = LocalTime.of(9, 0);
    private static final LocalTime DEFAULT_CLOSE = LocalTime.of(18, 0);

    @Transactional(readOnly = true)
    public WorkingHoursResponse get(UUID branchId) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        branchRepository.findByIdAndOrganizationId(branchId, actor.organizationId())
                .filter(branch -> actor.isAdmin() || branch.getStatus() == Status.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Branch", branchId));
        return toResponse(branchId, workingHoursRepository.findByBranchId(branchId));
    }

    @Transactional
    public WorkingHoursResponse replace(UUID branchId, WorkingHoursRequest request) {
        UUID organizationId = SecurityUtils.currentOrganizationId();
        Branch branch = findBranchInOrganization(branchId, organizationId);
        validate(request.days());

        Map<DayOfWeek, BranchWorkingHours> existing = new HashMap<>();
        workingHoursRepository.findByBranchId(branchId)
                .forEach(row -> existing.put(row.getDayOfWeek(), row));

        for (WorkingDayRequest day : request.days()) {
            BranchWorkingHours row = existing.get(day.dayOfWeek());
            if (row == null) {
                row = new BranchWorkingHours();
                row.setBranch(branch);
                row.setOrganizationId(organizationId);
                row.setDayOfWeek(day.dayOfWeek());
            }
            row.setClosed(day.closed());
            row.setOpenTime(day.closed() ? null : day.openTime());
            row.setCloseTime(day.closed() ? null : day.closeTime());
            workingHoursRepository.save(row);
        }
        return toResponse(branchId, workingHoursRepository.findByBranchId(branchId));
    }

    /** Gives a brand-new branch its working hours; called when a branch is created. */
    @Transactional
    public void initialize(Branch branch, List<WorkingDayRequest> days) {
        List<WorkingDayRequest> week = days != null ? days : defaultWeek();
        validate(week);

        for (WorkingDayRequest day : week) {
            BranchWorkingHours row = new BranchWorkingHours();
            row.setBranch(branch);
            row.setOrganizationId(branch.getOrganization().getId());
            row.setDayOfWeek(day.dayOfWeek());
            row.setClosed(day.closed());
            row.setOpenTime(day.closed() ? null : day.openTime());
            row.setCloseTime(day.closed() ? null : day.closeTime());
            workingHoursRepository.save(row);
        }
    }

    private List<WorkingDayRequest> defaultWeek() {
        return Arrays.stream(DayOfWeek.values())
                .map(day -> day.getValue() <= 5
                        ? new WorkingDayRequest(day, false, DEFAULT_OPEN, DEFAULT_CLOSE)
                        : new WorkingDayRequest(day, true, null, null))
                .toList();
    }

    private void validate(List<WorkingDayRequest> days) {
        Set<DayOfWeek> seen = EnumSet.noneOf(DayOfWeek.class);
        for (WorkingDayRequest day : days) {
            if (!seen.add(day.dayOfWeek())) {
                throw new BadRequestException("Duplicate day: " + day.dayOfWeek());
            }
            if (day.closed()) {
                if (day.openTime() != null || day.closeTime() != null) {
                    throw new BadRequestException(
                            day.dayOfWeek() + " is closed, so openTime and closeTime must be empty");
                }
            } else {
                if (day.openTime() == null || day.closeTime() == null) {
                    throw new BadRequestException(day.dayOfWeek() + " needs both openTime and closeTime");
                }
                if (!day.closeTime().isAfter(day.openTime())) {
                    throw new BadRequestException(day.dayOfWeek() + ": closeTime must be after openTime");
                }
            }
        }
    }

    private Branch findBranchInOrganization(UUID branchId, UUID organizationId) {
        return branchRepository.findByIdAndOrganizationId(branchId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch", branchId));
    }

    private WorkingHoursResponse toResponse(UUID branchId, List<BranchWorkingHours> rows) {
        List<WorkingDayResponse> days = rows.stream()
                .sorted(Comparator.comparing(BranchWorkingHours::getDayOfWeek))
                .map(row -> new WorkingDayResponse(
                        row.getDayOfWeek(), row.isClosed(), row.getOpenTime(), row.getCloseTime()))
                .toList();
        return new WorkingHoursResponse(branchId, days);
    }
}