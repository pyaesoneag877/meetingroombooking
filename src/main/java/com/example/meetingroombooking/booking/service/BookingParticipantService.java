package com.example.meetingroombooking.booking.service;

import com.example.meetingroombooking.booking.dto.AddParticipantsRequest;
import com.example.meetingroombooking.booking.dto.GuestInvite;
import com.example.meetingroombooking.booking.dto.ParticipantResponse;
import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.booking.entity.BookingParticipant;
import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.entity.ResponseStatus;
import com.example.meetingroombooking.booking.event.ParticipantRespondedEvent;
import com.example.meetingroombooking.booking.event.ParticipantsInvitedEvent;
import com.example.meetingroombooking.booking.repository.BookingParticipantRepository;
import com.example.meetingroombooking.booking.repository.BookingRepository;
import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.common.exception.BadRequestException;
import com.example.meetingroombooking.common.exception.DuplicateResourceException;
import com.example.meetingroombooking.common.exception.InvalidBookingStateException;
import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import com.example.meetingroombooking.common.security.AuthenticatedUser;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.user.entity.User;
import com.example.meetingroombooking.user.repository.UserRepository;
import com.example.meetingroombooking.user.service.ActorService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BookingParticipantService {

    private static final int MAX_INVITES_PER_REQUEST = 20;

    private final BookingParticipantRepository participantRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final ActorService actorService;
    private final EntityManager entityManager;
    private final BookingChangePolicy changePolicy;
    private final ApplicationEventPublisher events;

    @Transactional(readOnly = true)
    public List<ParticipantResponse> list(UUID bookingId) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        Booking booking = findBooking(bookingId);
        boolean manager = actor.isAdmin() || booking.getUser().getId().equals(actor.userId());
        if (!manager && !participantRepository.existsByBookingIdAndUserId(booking.getId(), actor.userId())) {
            throw new ResourceNotFoundException("Booking", bookingId);
        }
        return participantRepository.findByBookingWithUser(booking.getId()).stream()
                .map(participant -> ParticipantResponse.from(participant, manager))
                .toList();
    }

    @Transactional
    public List<ParticipantResponse> add(UUID bookingId, AddParticipantsRequest request) {
        User actor = actorService.requireActiveUser();
        Booking booking = findManageableBooking(bookingId, actor);
        changePolicy.requireOpen(booking, "Participants");

        List<UUID> userIds = request.userIds() == null ? List.of() : request.userIds();
        List<GuestInvite> guests = request.guests() == null ? List.of() : request.guests();
        int total = userIds.size() + guests.size();
        if (total == 0) {
            throw new BadRequestException("Invite at least one user or guest");
        }
        if (total > MAX_INVITES_PER_REQUEST) {
            throw new BadRequestException("At most " + MAX_INVITES_PER_REQUEST + " people can be invited at once");
        }
        if (new HashSet<>(userIds).size() != userIds.size()) {
            throw new BadRequestException("userIds contains duplicates");
        }
        Set<String> guestEmails = new HashSet<>();
        for (GuestInvite guest : guests) {
            if (!guestEmails.add(normalize(guest.email()))) {
                throw new BadRequestException("guests contains duplicate email addresses");
            }
        }
        if (userIds.contains(booking.getUser().getId())) {
            throw new BadRequestException("The organizer of a booking does not need to be invited");
        }

        long invited = participantRepository.countByBookingId(booking.getId());
        int capacity = booking.getMeetingRoom().getCapacity();
        if (invited + total + 1 > capacity) {
            throw new BadRequestException(
                    "The room holds at most " + capacity + " people, including the organizer");
        }

        UUID organizationId = SecurityUtils.currentOrganizationId();
        List<BookingParticipant> created = new ArrayList<>();
        for (UUID userId : userIds) {
            User invitedUser = userRepository.findByIdAndOrganizationId(userId, organizationId)
                    .filter(found -> found.getStatus() == Status.ACTIVE)
                    .orElseThrow(() -> new ResourceNotFoundException("User", userId));
            if (participantRepository.existsByBookingIdAndUserId(booking.getId(), userId)) {
                throw new DuplicateResourceException(invitedUser.getName() + " is already invited");
            }
            BookingParticipant participant = new BookingParticipant();
            participant.setBooking(booking);
            participant.setUser(invitedUser);
            created.add(participant);
        }
        for (GuestInvite guest : guests) {
            String email = normalize(guest.email());
            if (participantRepository.existsByBookingIdAndGuestEmailIgnoreCase(booking.getId(), email)) {
                throw new DuplicateResourceException(email + " is already invited");
            }
            BookingParticipant participant = new BookingParticipant();
            participant.setBooking(booking);
            participant.setGuestName(guest.name().trim());
            participant.setGuestEmail(email);
            created.add(participant);
        }

        participantRepository.saveAllAndFlush(created);
        List<UUID> invitedUserIds = created.stream()
                .filter(participant -> participant.getUser() != null)
                .map(participant -> participant.getUser().getId())
                .toList();
        List<ParticipantsInvitedEvent.GuestContact> invitedGuests = created.stream()
                .filter(participant -> participant.getUser() == null)
                .map(participant -> new ParticipantsInvitedEvent.GuestContact(
                        participant.getGuestName(), participant.getGuestEmail()))
                .toList();
        events.publishEvent(new ParticipantsInvitedEvent(booking.getId(), actor.getId(), invitedUserIds, invitedGuests));
        return created.stream().map(participant -> ParticipantResponse.from(participant, true)).toList();
    }

    @Transactional
    public void remove(UUID bookingId, UUID participantId) {
        User actor = actorService.requireActiveUser();
        Booking booking = findManageableBooking(bookingId, actor);
        changePolicy.requireOpen(booking, "Participants");

        BookingParticipant participant = participantRepository.findByIdAndBookingId(participantId, booking.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Participant", participantId));
        participantRepository.delete(participant);
    }

    @Transactional
    public ParticipantResponse respond(UUID bookingId, ResponseStatus response) {
        if (response == ResponseStatus.NOT_RESPONDED) {
            throw new BadRequestException("response must be ACCEPTED or DECLINED");
        }
        User actor = actorService.requireActiveUser();
        Booking booking = findBooking(bookingId);
        // only an invited user can answer; anyone else (the organizer included) just gets "not found"
        BookingParticipant participant = participantRepository.findByBookingIdAndUserId(booking.getId(), actor.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking", bookingId));
        changePolicy.requireOpen(booking, "Participants");

        ResponseStatus before = participant.getResponseStatus();
        participant.setResponseStatus(response);
        if (before != response) {
            events.publishEvent(new ParticipantRespondedEvent(booking.getId(), actor.getName(), response));
        }
        return ParticipantResponse.from(participant, false);
    }

    private Booking findBooking(UUID bookingId) {
        return bookingRepository
                .findByIdAndMeetingRoomBranchOrganizationId(bookingId, SecurityUtils.currentOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking", bookingId));
    }

    // organizer or admin only; the booking row is locked so concurrent invitations cannot exceed the capacity
    private Booking findManageableBooking(UUID bookingId, User actor) {
        Booking booking = findBooking(bookingId);
        if (!actor.getRole().isAdmin() && !booking.getUser().getId().equals(actor.getId())) {
            throw new ResourceNotFoundException("Booking", bookingId);
        }
        entityManager.refresh(booking, LockModeType.PESSIMISTIC_WRITE);
        return booking;
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}