package com.example.meetingroombooking.booking.service;

import com.example.meetingroombooking.booking.dto.BookingResponse;
import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.event.BookingStatusChangedEvent;
import com.example.meetingroombooking.booking.repository.BookingRepository;
import com.example.meetingroombooking.common.exception.BadRequestException;
import com.example.meetingroombooking.common.exception.InvalidBookingStateException;
import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.user.entity.User;
import com.example.meetingroombooking.user.service.ActorService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BookingLifecycleService {

    private final BookingRepository bookingRepository;
    private final ActorService actorService;
    private final BookingStatusHistoryService historyService;
    private final EntityManager entityManager;
    private final BookingChangePolicy changePolicy;
    private final BookingViewAssembler assembler;
    private final ApplicationEventPublisher events;

    @Transactional
    public BookingResponse confirm(UUID id) {
        User admin = actorService.requireActiveAdmin();
        Booking booking = lockBooking(id);
        requireTransition(booking, BookingStatus.CONFIRMED);
        if (!booking.getStartTime().isAfter(Instant.now())) {
            throw new InvalidBookingStateException("The booking has already started, so it can only be rejected");
        }
        return changeStatus(booking, BookingStatus.CONFIRMED, admin, null);
    }

    @Transactional
    public BookingResponse reject(UUID id, String reason) {
        User admin = actorService.requireActiveAdmin();
        Booking booking = lockBooking(id);
        if (booking.getBookingStatus() != BookingStatus.PENDING) {
            throw new InvalidBookingStateException(
                    "Only pending bookings can be rejected (current status: " + booking.getBookingStatus() + ")");
        }
        String cleanReason = reason.trim();
        booking.setCancellationReason(cleanReason);
        return changeStatus(booking, BookingStatus.CANCELLED, admin, cleanReason);
    }

    @Transactional
    public BookingResponse cancel(UUID id, String reason) {
        User actor = actorService.requireActiveUser();
        Booking booking = lockBooking(id);

        boolean isAdmin = actor.getRole().isAdmin();
        boolean isOwner = booking.getUser().getId().equals(actor.getId());
        if (!isAdmin && !isOwner) {
            // do not reveal that someone else's booking exists
            throw new ResourceNotFoundException("Booking", id);
        }
        requireTransition(booking, BookingStatus.CANCELLED);

        String cleanReason = reason == null || reason.isBlank() ? null : reason.trim();
        if (!isOwner && cleanReason == null) {
            throw new BadRequestException("A reason is required when cancelling someone else's booking");
        }

        if (isAdmin) {
            if (!booking.getEndTime().isAfter(Instant.now())) {
                throw new InvalidBookingStateException("A booking that has ended can no longer be cancelled");
            }
        } else {
            changePolicy.requireBeforeCutoff(booking, "cancelled");
        }

        booking.setCancellationReason(cleanReason);
        return changeStatus(booking, BookingStatus.CANCELLED, actor, cleanReason);
    }

    @Transactional
    public BookingResponse markCompleted(UUID id) {
        User admin = actorService.requireActiveAdmin();
        Booking booking = lockBooking(id);
        requireTransition(booking, BookingStatus.COMPLETED);
        if (booking.getEndTime().isAfter(Instant.now())) {
            throw new InvalidBookingStateException("A booking can only be completed after it has ended");
        }
        return changeStatus(booking, BookingStatus.COMPLETED, admin, null);
    }

    @Transactional
    public BookingResponse markNoShow(UUID id) {
        User admin = actorService.requireActiveAdmin();
        Booking booking = lockBooking(id);
        requireTransition(booking, BookingStatus.NO_SHOW);
        if (booking.getStartTime().isAfter(Instant.now())) {
            throw new InvalidBookingStateException("A booking can only be marked as no-show after it has started");
        }
        return changeStatus(booking, BookingStatus.NO_SHOW, admin, null);
    }

    /** Moves a booking the caller has already loaded, locked and authorised (used for bulk actions). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void transition(Booking booking, BookingStatus target, User actor, String reason) {
        requireTransition(booking, target);
        BookingStatus previous = booking.getBookingStatus();
        booking.setBookingStatus(target);
        if (target == BookingStatus.CANCELLED) {
            booking.setCancellationReason(reason);
        }
        historyService.record(booking, previous, target, actor, reason);
    }

    private Booking lockBooking(UUID id) {
        Booking booking = bookingRepository
                .findByIdAndMeetingRoomBranchOrganizationId(id, SecurityUtils.currentOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking", id));
        // re-read the row under a write lock, so two admins acting at the same moment cannot both succeed
        entityManager.refresh(booking, LockModeType.PESSIMISTIC_WRITE);
        return booking;
    }

    private void requireTransition(Booking booking, BookingStatus target) {
        if (!booking.getBookingStatus().canTransitionTo(target)) {
            throw new InvalidBookingStateException(
                    "A booking cannot change from " + booking.getBookingStatus() + " to " + target);
        }
    }

    private BookingResponse changeStatus(Booking booking, BookingStatus target, User actor, String reason) {
        BookingStatus previous = booking.getBookingStatus();
        booking.setBookingStatus(target);
        if (target == BookingStatus.CANCELLED && booking.getBookingSeries() != null) {
            // one occurrence leaves the pattern of its series
            booking.setSeriesException(true);
        }
        historyService.record(booking, previous, target, actor, reason);
        events.publishEvent(new BookingStatusChangedEvent(booking.getId(), actor.getId(), previous, target, reason));
        return assembler.toResponse(booking);
    }
}