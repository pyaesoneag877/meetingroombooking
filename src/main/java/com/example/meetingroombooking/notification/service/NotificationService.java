package com.example.meetingroombooking.notification.service;

import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.booking.event.ParticipantsInvitedEvent.GuestContact;
import com.example.meetingroombooking.notification.email.EmailDispatchTrigger;
import com.example.meetingroombooking.notification.entity.Channel;
import com.example.meetingroombooking.notification.entity.Notification;
import com.example.meetingroombooking.notification.entity.NotificationStatus;
import com.example.meetingroombooking.notification.entity.NotificationType;
import com.example.meetingroombooking.notification.repository.NotificationRepository;
import com.example.meetingroombooking.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository repository;
    private final EmailDispatchTrigger dispatchTrigger;

    /**
     * One in-app notification (delivered as it is saved) and one queued email per distinct recipient.
     * The emails are sent after the surrounding transaction has committed.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void notifyUsers(Collection<User> recipients, NotificationType type, Booking booking,
                            String title, String message) {
        Set<UUID> seen = new HashSet<>();
        boolean emailQueued = false;
        for (User recipient : recipients) {
            if (!seen.add(recipient.getId())) {
                continue;
            }
            Notification inApp = base(type, booking, title, message, Channel.IN_APP);
            inApp.setUser(recipient);
            inApp.setNotificationStatus(NotificationStatus.SENT);
            inApp.setSentAt(Instant.now());
            repository.save(inApp);

            if (recipient.getEmail() != null && !recipient.getEmail().isBlank()) {
                Notification email = base(type, booking, title, message, Channel.EMAIL);
                email.setUser(recipient);
                email.setRecipientEmail(recipient.getEmail());
                email.setRecipientName(recipient.getName());
                repository.save(email);
                emailQueued = true;
            }
        }
        if (emailQueued) {
            dispatchTrigger.requestAfterCommit();
        }
    }

    /** Outside guests have no account, so they only get an email. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void emailGuests(Collection<GuestContact> guests, NotificationType type, Booking booking,
                            String title, String message) {
        Set<String> seen = new HashSet<>();
        boolean emailQueued = false;
        for (GuestContact guest : guests) {
            String address = guest.email().trim().toLowerCase(Locale.ROOT);
            if (!seen.add(address)) {
                continue;
            }
            Notification email = base(type, booking, title, message, Channel.EMAIL);
            email.setRecipientEmail(address);
            email.setRecipientName(guest.name());
            repository.save(email);
            emailQueued = true;
        }
        if (emailQueued) {
            dispatchTrigger.requestAfterCommit();
        }
    }

    private Notification base(NotificationType type, Booking booking, String title, String message, Channel channel) {
        Notification notification = new Notification();
        notification.setBooking(booking);
        notification.setNotificationType(type);
        notification.setChannel(channel);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setNotificationStatus(NotificationStatus.PENDING);
        return notification;
    }
}