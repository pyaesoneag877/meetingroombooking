package com.example.meetingroombooking.booking.service;

import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.repository.BookingRepository;
import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.common.exception.BadRequestException;
import com.example.meetingroombooking.common.exception.BookingConflictException;
import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import com.example.meetingroombooking.organization.service.WorkingHoursPolicy;
import com.example.meetingroombooking.room.entity.MeetingRoom;
import com.example.meetingroombooking.room.repository.MeetingRoomRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The checks that creating and rescheduling a booking have in common. */
@Service
@RequiredArgsConstructor
public class BookingSlotService {

    private static final Duration MIN_DURATION = Duration.ofMinutes(15);
    // the statuses that keep a room occupied; must match the WHERE clause of ex_booking_no_overlap
    private static final List<BookingStatus> OCCUPYING_STATUSES =
            List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED);

    private final MeetingRoomRepository roomRepository;
    private final BookingRepository bookingRepository;
    private final WorkingHoursPolicy workingHoursPolicy;

    /** Validates the requested slot and returns the room, locked so requests for the same room queue up. */
    @Transactional(propagation = Propagation.MANDATORY)
    public MeetingRoom prepare(UUID roomId, UUID organizationId, int attendeeCount, Instant start, Instant end) {
        validateTimes(start, end);
        MeetingRoom room = findBookableRoom(roomId, organizationId, attendeeCount);
        workingHoursPolicy.requireOpen(room.getBranch().getId(), organizationId, start, end);
        return lockRoom(room);
    }

    /** The room checks that single bookings and series share, optionally locking the room. */
    @Transactional(propagation = Propagation.MANDATORY)
    public MeetingRoom bookableRoom(UUID roomId, UUID organizationId, int attendeeCount, boolean lock) {
        MeetingRoom room = findBookableRoom(roomId, organizationId, attendeeCount);
        return lock ? lockRoom(room) : room;
    }

    private MeetingRoom findBookableRoom(UUID roomId, UUID organizationId, int attendeeCount) {
        MeetingRoom room = roomRepository.findByIdAndBranchOrganizationId(roomId, organizationId)
                .filter(found -> found.getStatus() == Status.ACTIVE
                        && found.getBranch().getStatus() == Status.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting room", roomId));
        if (attendeeCount > room.getCapacity()) {
            throw new BadRequestException("The room holds at most " + room.getCapacity() + " people");
        }
        return room;
    }

    // a concurrent request for this room waits here until the first one commits, then sees that
    // booking in the overlap check and gets a clean 409
    private MeetingRoom lockRoom(MeetingRoom room) {
        return roomRepository.findWithLockById(room.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Meeting room", room.getId()));
    }

    /** @param excludeBookingId a booking that must not count as a conflict (the one being moved), or null */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireFree(UUID roomId, Instant start, Instant end, UUID excludeBookingId) {
        boolean taken = excludeBookingId == null
                ? bookingRepository.existsOverlap(roomId, start, end, OCCUPYING_STATUSES)
                : bookingRepository.existsOverlapExcluding(roomId, excludeBookingId, start, end, OCCUPYING_STATUSES);
        if (taken) {
            throw new BookingConflictException();
        }
    }

    /** Turns the exclusion constraint violation of a lost race into a clean 409; anything else is returned as-is. */
    public RuntimeException translate(DataIntegrityViolationException ex) {
        String message = ex.getMostSpecificCause().getMessage();
        if (message != null && message.contains("ex_booking_no_overlap")) {
            return new BookingConflictException();
        }
        return ex;
    }

    private void validateTimes(Instant start, Instant end) {
        if (!end.isAfter(start)) {
            throw new BadRequestException("endTime must be after startTime");
        }
        if (start.isBefore(Instant.now())) {
            throw new BadRequestException("Booking must start in the future");
        }
        if (Duration.between(start, end).compareTo(MIN_DURATION) < 0) {
            throw new BadRequestException("A booking must last at least 15 minutes");
        }
    }
}