package com.example.meetingroombooking.booking.rsvp;

import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.booking.entity.BookingParticipant;
import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.entity.ResponseStatus;
import com.example.meetingroombooking.booking.event.ParticipantRespondedEvent;
import com.example.meetingroombooking.booking.repository.BookingParticipantRepository;
import com.example.meetingroombooking.booking.service.BookingChangePolicy;
import com.example.meetingroombooking.common.exception.BadRequestException;
import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import com.example.meetingroombooking.room.entity.MeetingRoom;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class RsvpService {

    private final BookingParticipantRepository participantRepository;
    private final RsvpTokenService tokenService;
    private final BookingChangePolicy changePolicy;
    private final ApplicationEventPublisher events;

    @Transactional(readOnly = true)
    public RsvpInvitationResponse view(String token) {
        return toView(find(token));
    }

    @Transactional
    public RsvpInvitationResponse respond(String token, ResponseStatus response) {
        if (response == ResponseStatus.NOT_RESPONDED) {
            throw new BadRequestException("response must be ACCEPTED or DECLINED");
        }
        BookingParticipant participant = find(token);
        Booking booking = participant.getBooking();
        changePolicy.requireOpen(booking, "Responses");

        ResponseStatus before = participant.getResponseStatus();
        participant.setResponseStatus(response);
        if (before != response) {
            events.publishEvent(new ParticipantRespondedEvent(booking.getId(), participant.getGuestName(), response));
        }
        return toView(participant);
    }

    // a wrong, forged, removed or expired link all look the same from the outside
    private BookingParticipant find(String token) {
        ResourceNotFoundException notFound = new ResourceNotFoundException("Invitation not found or expired");
        BookingParticipant participant = tokenService.verify(token)
                .flatMap(participantRepository::findById)
                .filter(found -> found.getUser() == null)
                .orElseThrow(() -> notFound);
        if (!participant.getBooking().getEndTime().isAfter(Instant.now())) {
            throw notFound;
        }
        return participant;
    }

    private RsvpInvitationResponse toView(BookingParticipant participant) {
        Booking booking = participant.getBooking();
        MeetingRoom room = booking.getMeetingRoom();
        BookingStatus status = booking.getBookingStatus();
        return new RsvpInvitationResponse(
                booking.getTitle(),
                room.getRoomName(),
                room.getBranch().getBranchName(),
                room.getLocation(),
                booking.getStartTime(),
                booking.getEndTime(),
                room.getBranch().getOrganization().getTimeZone(),
                booking.getUser().getName(),
                participant.getGuestName(),
                participant.getResponseStatus(),
                status,
                status == BookingStatus.PENDING || status == BookingStatus.CONFIRMED);
    }
}