package com.example.meetingroombooking.booking.rsvp;

import com.example.meetingroombooking.booking.repository.BookingParticipantRepository;
import com.example.meetingroombooking.notification.email.GuestLinkResolver;
import com.example.meetingroombooking.notification.entity.Notification;
import com.example.meetingroombooking.notification.entity.NotificationType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class RsvpLinkService implements GuestLinkResolver {

    private final BookingParticipantRepository participantRepository;
    private final RsvpTokenService tokenService;
    private final String frontendUrl;

    public RsvpLinkService(BookingParticipantRepository participantRepository, RsvpTokenService tokenService,
                           @Value("${app.frontend-url}") String frontendUrl) {
        this.participantRepository = participantRepository;
        this.tokenService = tokenService;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
    }

    @Override
    @Transactional(readOnly = true)
    public String linkFor(Notification notification) {
        boolean forGuest = notification.getUser() == null
                && notification.getBooking() != null
                && notification.getRecipientEmail() != null;
        // nothing is left to answer on a cancelled booking
        if (!forGuest || notification.getNotificationType() == NotificationType.BOOKING_CANCELLED) {
            return null;
        }
        return participantRepository
                .findByBookingIdAndGuestEmailIgnoreCase(notification.getBooking().getId(),
                        notification.getRecipientEmail())
                .map(participant -> frontendUrl + "/rsvp/" + tokenService.create(participant.getId()))
                .orElse(null);
    }
}