package com.example.meetingroombooking.booking.service;

import com.example.meetingroombooking.booking.dto.BookingResponse;
import com.example.meetingroombooking.booking.dto.UpdateBookingRequest;
import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.entity.ResponseStatus;
import com.example.meetingroombooking.booking.event.BookingRescheduledEvent;
import com.example.meetingroombooking.booking.repository.BookingParticipantRepository;
import com.example.meetingroombooking.booking.repository.BookingRepository;
import com.example.meetingroombooking.common.exception.InvalidBookingStateException;
import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.room.entity.MeetingRoom;
import com.example.meetingroombooking.user.entity.User;
import com.example.meetingroombooking.user.service.ActorService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BookingRescheduleService {

    private final BookingRepository bookingRepository;
    private final ActorService actorService;
    private final BookingSlotService slotService;
    private final BookingChangePolicy changePolicy;
    private final BookingStatusHistoryService historyService;
    private final EntityManager entityManager;
    private final BookingParticipantRepository participantRepository;
    private final BookingEquipmentService equipmentService;
    private final BookingViewAssembler assembler;
    private final ApplicationEventPublisher events;

    @Transactional
    public BookingResponse reschedule(UUID id, UpdateBookingRequest request) {
        User actor = actorService.requireActiveUser();
        UUID organizationId = SecurityUtils.currentOrganizationId();
        boolean isAdmin = actor.getRole().isAdmin();

        Booking booking = bookingRepository.findByIdAndMeetingRoomBranchOrganizationId(id, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking", id));
        if (!isAdmin && !booking.getUser().getId().equals(actor.getId())) {
            // do not reveal that someone else's booking exists
            throw new ResourceNotFoundException("Booking", id);
        }
        // booking row first, room row second; re-read under a write lock so the status below is current
        entityManager.refresh(booking, LockModeType.PESSIMISTIC_WRITE);

        BookingStatus current = booking.getBookingStatus();
        if (current != BookingStatus.PENDING && current != BookingStatus.CONFIRMED) {
            throw new InvalidBookingStateException(
                    "Only pending or confirmed bookings can be rescheduled (current status: " + current + ")");
        }
        if (!booking.getStartTime().isAfter(Instant.now())) {
            throw new InvalidBookingStateException("A booking that has already started cannot be rescheduled");
        }
        if (!isAdmin) {
            changePolicy.requireBeforeCutoff(booking, "rescheduled");
        }

        String oldRoomName = booking.getMeetingRoom().getRoomName();
        UUID oldRoomId = booking.getMeetingRoom().getId();
        Instant oldStart = booking.getStartTime();
        Instant oldEnd = booking.getEndTime();

        MeetingRoom room = slotService.prepare(request.roomId(), organizationId,
                request.attendeeCount(), request.startTime(), request.endTime());
        slotService.requireFree(room.getId(), request.startTime(), request.endTime(), booking.getId());

        boolean moved = !room.getId().equals(oldRoomId)
                || !request.startTime().equals(oldStart)
                || !request.endTime().equals(oldEnd);

        boolean roomChanged = !room.getId().equals(oldRoomId);

        booking.setMeetingRoom(room);
        booking.setTitle(request.title().trim());
        booking.setPurpose(request.purpose() == null || request.purpose().isBlank()
                ? null : request.purpose().trim());
        booking.setStartTime(request.startTime());
        booking.setEndTime(request.endTime());
        booking.setAttendeeCount(request.attendeeCount());
        if (moved) {
            // the old reminder was for the old slot
            booking.setReminderSentAt(null);
        }

        if (booking.getBookingSeries() != null) {
            // this occurrence no longer follows the pattern of its series
            booking.setSeriesException(true);
        }

        // the approval was for the old slot: an ordinary user moving a confirmed booking needs approval again
        boolean approvalReset = moved && !isAdmin && current == BookingStatus.CONFIRMED;
        if (approvalReset) {
            booking.setBookingStatus(BookingStatus.PENDING);
        }

        try {
            bookingRepository.saveAndFlush(booking);
        } catch (DataIntegrityViolationException ex) {
            throw slotService.translate(ex);
        }

        int removedEquipment = 0;
        if (request.equipment() != null) {
            equipmentService.apply(booking, room, request.equipment());
        } else if (roomChanged) {
            // the items of the old room do not exist in the new one
            removedEquipment = equipmentService.removeAll(booking);
        }

        if (moved) {
            historyService.record(booking, current, booking.getBookingStatus(), actor,
                    describeMove(oldRoomName, oldStart, oldEnd, room.getRoomName(),
                            request.startTime(), request.endTime(), approvalReset, removedEquipment));

            // the invitees agreed to the old slot, so their answers start over
            participantRepository.resetResponses(booking.getId(), ResponseStatus.NOT_RESPONDED, Instant.now());
            events.publishEvent(new BookingRescheduledEvent(booking.getId(), actor.getId(), approvalReset));
        }
        return assembler.toResponse(booking);
    }

    private String describeMove(String oldRoom, Instant oldStart, Instant oldEnd,
                                String newRoom, Instant newStart, Instant newEnd,
                                boolean approvalReset, int removedEquipment) {
        String text = "Rescheduled from " + oldRoom + " " + oldStart + " - " + oldEnd
                + " to " + newRoom + " " + newStart + " - " + newEnd;
        if (approvalReset) {
            text += " (approval reset)";
        }
        if (removedEquipment > 0) {
            text += " (equipment selection removed)";
        }
        return text;
    }
}