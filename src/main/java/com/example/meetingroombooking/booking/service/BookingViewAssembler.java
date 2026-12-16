package com.example.meetingroombooking.booking.service;

import com.example.meetingroombooking.booking.dto.BookingEquipmentResponse;
import com.example.meetingroombooking.booking.dto.BookingResponse;
import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.booking.entity.BookingEquipment;
import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.entity.ResponseStatus;
import com.example.meetingroombooking.booking.repository.BookingEquipmentRepository;
import com.example.meetingroombooking.booking.repository.BookingParticipantRepository;
import com.example.meetingroombooking.common.security.AuthenticatedUser;
import com.example.meetingroombooking.common.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Builds the full booking response (counts, equipment, what the caller may do). Call inside a transaction. */
@Component
@RequiredArgsConstructor
public class BookingViewAssembler {

    private final BookingParticipantRepository participantRepository;
    private final BookingEquipmentRepository equipmentRepository;
    private final BookingChangePolicy changePolicy;

    public BookingResponse toResponse(Booking booking) {
        return toResponses(List.of(booking)).get(0);
    }

    /** Loads the participants and equipment of all the bookings with three queries, whatever their number. */
    public List<BookingResponse> toResponses(List<Booking> bookings) {
        if (bookings.isEmpty()) {
            return List.of();
        }
        AuthenticatedUser actor = SecurityUtils.currentUser();
        List<UUID> ids = bookings.stream().map(Booking::getId).toList();

        Map<UUID, Long> counts = new HashMap<>();
        participantRepository.countByBookingIds(ids)
                .forEach(row -> counts.put(row.getBookingId(), row.getTotal()));

        Map<UUID, ResponseStatus> answers = new HashMap<>();
        participantRepository.findAnswersOfUser(ids, actor.userId())
                .forEach(row -> answers.put(row.getBookingId(), row.getAnswer()));

        Map<UUID, List<BookingEquipmentResponse>> equipment = new HashMap<>();
        for (BookingEquipment item : equipmentRepository.findByBookingIds(ids)) {
            equipment.computeIfAbsent(item.getBooking().getId(), key -> new ArrayList<>())
                    .add(BookingEquipmentResponse.from(item));
        }

        Instant now = Instant.now();
        return bookings.stream()
                .map(booking -> build(booking, actor, now,
                        counts.getOrDefault(booking.getId(), 0L),
                        answers.get(booking.getId()),
                        equipment.getOrDefault(booking.getId(), List.of())))
                .toList();
    }

    private BookingResponse build(Booking booking, AuthenticatedUser actor, Instant now, long participantCount,
                                  ResponseStatus myResponse, List<BookingEquipmentResponse> equipment) {
        boolean admin = actor.isAdmin();
        boolean organizer = booking.getUser().getId().equals(actor.userId());
        BookingStatus status = booking.getBookingStatus();
        boolean open = status == BookingStatus.PENDING || status == BookingStatus.CONFIRMED;
        boolean notEnded = booking.getEndTime().isAfter(now);
        boolean notStarted = booking.getStartTime().isAfter(now);
        boolean beforeCutoff = changePolicy.isBeforeCutoff(booking);

        // these mirror the rules the commands enforce (cancel, reschedule, participants/equipment, confirm)
        boolean canCancel = open && ((admin && notEnded) || (organizer && beforeCutoff));
        boolean canReschedule = open && notStarted && (admin || (organizer && beforeCutoff));
        boolean canEdit = open && notEnded && (admin || organizer);
        boolean canApprove = admin && status == BookingStatus.PENDING && notStarted;

        return new BookingResponse(
                booking.getId(),
                booking.getMeetingRoom().getId(),
                booking.getMeetingRoom().getRoomName(),
                booking.getMeetingRoom().getBranch().getId(),
                booking.getMeetingRoom().getBranch().getBranchName(),
                booking.getUser().getId(),
                booking.getUser().getName(),
                booking.getTitle(),
                booking.getPurpose(),
                booking.getStartTime(),
                booking.getEndTime(),
                booking.getAttendeeCount(),
                status,
                booking.getCancellationReason(),
                booking.getCreatedAt(),
                participantCount,
                myResponse,
                equipment,
                canCancel,
                canReschedule,
                canEdit,
                canApprove,
                booking.getBookingSeries() != null ? booking.getBookingSeries().getId() : null,
                booking.isSeriesException());
    }
}