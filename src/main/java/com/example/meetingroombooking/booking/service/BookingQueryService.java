package com.example.meetingroombooking.booking.service;

import com.example.meetingroombooking.booking.dto.BookingResponse;
import com.example.meetingroombooking.booking.dto.BookingScope;
import com.example.meetingroombooking.booking.dto.BookingTiming;
import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.repository.BookingFilter;
import com.example.meetingroombooking.booking.repository.BookingRepository;
import com.example.meetingroombooking.booking.repository.BookingSpecifications;
import com.example.meetingroombooking.common.exception.BadRequestException;
import com.example.meetingroombooking.common.security.AuthenticatedUser;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.common.util.PageableUtils;
import com.example.meetingroombooking.organization.entity.Organization;
import com.example.meetingroombooking.organization.repository.OrganizationRepository;
import com.example.meetingroombooking.user.service.ActorService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BookingQueryService {

    private static final Set<String> SORTABLE_FIELDS = Set.of("startTime", "endTime", "createdAt");

    private final BookingRepository bookingRepository;
    private final OrganizationRepository organizationRepository;
    private final ActorService actorService;
    private final BookingViewAssembler assembler;

    @Transactional(readOnly = true)
    public Page<BookingResponse> list(BookingScope scope, List<BookingStatus> statuses, UUID roomId, UUID branchId,
                                      LocalDate dateFrom, LocalDate dateTo, BookingTiming timing, String search,
                                      UUID userId, Pageable pageable) {
        PageableUtils.requireSortableBy(pageable, SORTABLE_FIELDS);
        if (dateFrom != null && dateTo != null && dateFrom.isAfter(dateTo)) {
            throw new BadRequestException("dateFrom must not be after dateTo");
        }

        AuthenticatedUser actor = SecurityUtils.currentUser();
        if (scope == BookingScope.ALL) {
            // an organization-wide list needs a real, current admin (checked in the database, not the token)
            actorService.requireActiveAdmin();
        } else if (userId != null) {
            throw new BadRequestException("userId can only be combined with scope=ALL");
        }
        UUID organizerId = switch (scope) {
            case MINE -> actor.userId();
            case ALL -> userId;
            case INVITED -> null;
        };
        UUID invitedUserId = scope == BookingScope.INVITED ? actor.userId() : null;

        // calendar days are read in the organization's time zone
        ZoneId zone = organizationRepository.findById(actor.organizationId())
                .map(Organization::getTimeZone)
                .map(ZoneId::of)
                .orElse(ZoneId.of("UTC"));
        Instant startFrom = dateFrom == null ? null : dateFrom.atStartOfDay(zone).toInstant();
        Instant startBefore = dateTo == null ? null : dateTo.plusDays(1).atStartOfDay(zone).toInstant();

        BookingFilter filter = new BookingFilter(actor.organizationId(), organizerId, invitedUserId, statuses,
                roomId, branchId, startFrom, startBefore, timing, Instant.now(), search);
        Page<Booking> page = bookingRepository.findAll(BookingSpecifications.filter(filter), pageable);
        return new PageImpl<>(assembler.toResponses(page.getContent()), pageable, page.getTotalElements());
    }
}