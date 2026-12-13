package com.example.meetingroombooking.booking.service;

import com.example.meetingroombooking.booking.dto.BookingHistoryResponse;
import com.example.meetingroombooking.booking.dto.BookingResponse;
import com.example.meetingroombooking.booking.dto.CreateBookingRequest;
import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.repository.BookingRepository;
import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.common.exception.BadRequestException;
import com.example.meetingroombooking.common.exception.BookingConflictException;
import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import com.example.meetingroombooking.common.exception.UnauthorizedException;
import com.example.meetingroombooking.common.security.AuthenticatedUser;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.organization.service.WorkingHoursPolicy;
import com.example.meetingroombooking.room.entity.MeetingRoom;
import com.example.meetingroombooking.room.repository.MeetingRoomRepository;
import com.example.meetingroombooking.user.entity.User;
import com.example.meetingroombooking.user.repository.UserRepository;
import com.example.meetingroombooking.user.service.ActorService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BookingService {

    private static final Duration MIN_DURATION = Duration.ofMinutes(15);
    // the statuses that keep a room occupied; must match the WHERE clause of ex_booking_no_overlap
    private static final List<BookingStatus> OCCUPYING_STATUSES =
            List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED);

    private final BookingRepository bookingRepository;
    private final MeetingRoomRepository roomRepository;
    private final UserRepository userRepository;
    private final WorkingHoursPolicy workingHoursPolicy;
    private final ActorService actorService;
    private final BookingStatusHistoryService historyService;

    @Transactional
    public BookingResponse create(CreateBookingRequest request) {
        Instant start = request.startTime();
        Instant end = request.endTime();
        validateTimes(start, end);

        AuthenticatedUser actor = SecurityUtils.currentUser();
        // role and status come from the database, not from the (possibly stale) token
        User user = actorService.requireActiveUser();

        MeetingRoom room = roomRepository.findByIdAndBranchOrganizationId(request.roomId(), actor.organizationId())
                .filter(found -> found.getStatus() == Status.ACTIVE
                        && found.getBranch().getStatus() == Status.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting room", request.roomId()));

        if (request.attendeeCount() > room.getCapacity()) {
            throw new BadRequestException("The room holds at most " + room.getCapacity() + " people");
        }
        workingHoursPolicy.requireOpen(room.getBranch().getId(), actor.organizationId(), start, end);

        // serialize bookings of the same room: a concurrent request waits here until the first one
        // commits, then sees that booking in the overlap check below and gets a clean 409
        roomRepository.findWithLockById(room.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Meeting room", request.roomId()));

        // friendly early check; the database constraint below is what really guarantees correctness
        if (bookingRepository.existsOverlap(room.getId(), start, end, OCCUPYING_STATUSES)) {
            throw new BookingConflictException();
        }

        Booking booking = new Booking();
        booking.setMeetingRoom(room);
        booking.setUser(user);
        booking.setTitle(request.title().trim());
        booking.setPurpose(request.purpose() == null || request.purpose().isBlank()
                ? null : request.purpose().trim());
        booking.setStartTime(start);
        booking.setEndTime(end);
        booking.setAttendeeCount(request.attendeeCount());
        // an admin has nobody to approve the booking, so it is confirmed right away
        booking.setBookingStatus(user.getRole().isAdmin() ? BookingStatus.CONFIRMED : BookingStatus.PENDING);

        try {
            Booking saved = bookingRepository.saveAndFlush(booking);
            historyService.record(saved, null, saved.getBookingStatus(), user, null);
            return BookingResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            // two requests passed the check above at the same time; the exclusion constraint rejected the loser
            if (isOverlapViolation(ex)) {
                throw new BookingConflictException();
            }
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public BookingResponse get(UUID id) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        return bookingRepository.findByIdAndMeetingRoomBranchOrganizationId(id, actor.organizationId())
                .filter(booking -> actor.isAdmin() || booking.getUser().getId().equals(actor.userId()))
                .map(BookingResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Booking", id));
    }

    @Transactional(readOnly = true)
    public List<BookingHistoryResponse> history(UUID id) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        Booking booking = bookingRepository.findByIdAndMeetingRoomBranchOrganizationId(id, actor.organizationId())
                .filter(found -> actor.isAdmin() || found.getUser().getId().equals(actor.userId()))
                .orElseThrow(() -> new ResourceNotFoundException("Booking", id));
        return historyService.list(booking.getId());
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

    private boolean isOverlapViolation(DataIntegrityViolationException ex) {
        String message = ex.getMostSpecificCause().getMessage();
        return message != null && message.contains("ex_booking_no_overlap");
    }
}