package com.example.meetingroombooking.organization.service;

import com.example.meetingroombooking.common.exception.BadRequestException;
import com.example.meetingroombooking.organization.entity.BranchWorkingHours;
import com.example.meetingroombooking.organization.entity.Organization;
import com.example.meetingroombooking.organization.repository.BranchWorkingHoursRepository;
import com.example.meetingroombooking.organization.repository.OrganizationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class WorkingHoursPolicy {

    private final BranchWorkingHoursRepository workingHoursRepository;
    private final OrganizationRepository organizationRepository;

    /**
     * Throws unless [start, end) fits the branch's working hours. Every branch always has working
     * hours, so a branch without any is treated as closed.
     */
    public void requireOpen(UUID branchId, UUID organizationId, Instant start, Instant end) {
        List<BranchWorkingHours> rows = workingHoursRepository.findByBranchId(branchId);
        if (rows.isEmpty()) {
            throw new BadRequestException("The branch has no working hours configured");
        }
        Map<DayOfWeek, BranchWorkingHours> week = toWeek(rows);
        ZoneId zone = zoneOf(organizationId);
        if (!fits(week, zone, start, end)) {
            throw new BadRequestException(describeViolation(week, zone, start, end));
        }
    }

    /** Ids of the organization's branches that have working hours and are closed during [start, end). */
    public Set<UUID> findClosedBranchIds(UUID organizationId, Instant start, Instant end) {
        List<BranchWorkingHours> rows = workingHoursRepository.findByOrganizationId(organizationId);
        if (rows.isEmpty()) {
            return Set.of();
        }
        Map<UUID, Map<DayOfWeek, BranchWorkingHours>> weeksByBranch = new HashMap<>();
        for (BranchWorkingHours row : rows) {
            weeksByBranch
                    .computeIfAbsent(row.getBranch().getId(), key -> new HashMap<>())
                    .put(row.getDayOfWeek(), row);
        }

        ZoneId zone = zoneOf(organizationId);
        Set<UUID> closed = new HashSet<>();
        weeksByBranch.forEach((branchId, week) -> {
            if (!fits(week, zone, start, end)) {
                closed.add(branchId);
            }
        });
        return closed;
    }

    private boolean fits(Map<DayOfWeek, BranchWorkingHours> week, ZoneId zone, Instant start, Instant end) {
        ZonedDateTime from = start.atZone(zone);
        ZonedDateTime to = end.atZone(zone);
        if (!from.toLocalDate().equals(to.toLocalDate())) {
            return false;
        }
        BranchWorkingHours day = week.get(from.getDayOfWeek());
        if (day == null || day.isClosed()) {
            return false;
        }
        return !from.toLocalTime().isBefore(day.getOpenTime())
                && !to.toLocalTime().isAfter(day.getCloseTime());
    }

    private String describeViolation(Map<DayOfWeek, BranchWorkingHours> week, ZoneId zone,
                                     Instant start, Instant end) {
        ZonedDateTime from = start.atZone(zone);
        ZonedDateTime to = end.atZone(zone);
        if (!from.toLocalDate().equals(to.toLocalDate())) {
            return "A booking must start and end on the same day";
        }
        BranchWorkingHours day = week.get(from.getDayOfWeek());
        if (day == null || day.isClosed()) {
            return "The branch is closed on " + from.getDayOfWeek();
        }
        return "The booking must be within the branch working hours ("
                + day.getOpenTime() + "-" + day.getCloseTime() + ", " + zone + ")";
    }

    private Map<DayOfWeek, BranchWorkingHours> toWeek(List<BranchWorkingHours> rows) {
        Map<DayOfWeek, BranchWorkingHours> week = new HashMap<>();
        rows.forEach(row -> week.put(row.getDayOfWeek(), row));
        return week;
    }

    private ZoneId zoneOf(UUID organizationId) {
        return organizationRepository.findById(organizationId)
                .map(Organization::getTimeZone)
                .map(ZoneId::of)
                .orElse(ZoneId.of("UTC"));
    }

    /** Loads the branch's opening hours once, for checking many slots cheaply (no hours means closed). */
    public BiPredicate<Instant, Instant> openCheck(UUID branchId, UUID organizationId) {
        List<BranchWorkingHours> rows = workingHoursRepository.findByBranchId(branchId);
        if (rows.isEmpty()) {
            return (start, end) -> false;
        }
        Map<DayOfWeek, BranchWorkingHours> week = toWeek(rows);
        ZoneId zone = zoneOf(organizationId);
        return (start, end) -> fits(week, zone, start, end);
    }
}