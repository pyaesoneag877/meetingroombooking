package com.example.meetingroombooking.notification.service;

import com.example.meetingroombooking.booking.entity.Booking;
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
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository repository;

    /** Creates one in-app notification per distinct recipient. An in-app notification is delivered as it is saved. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void notifyUsers(Collection<User> recipients, NotificationType type, Booking booking,
                            String title, String message) {
        Instant now = Instant.now();
        Set<UUID> seen = new HashSet<>();
        for (User recipient : recipients) {
            if (!seen.add(recipient.getId())) {
                continue;
            }
            Notification notification = new Notification();
            notification.setUser(recipient);
            notification.setBooking(booking);
            notification.setNotificationType(type);
            notification.setChannel(Channel.IN_APP);
            notification.setTitle(title);
            notification.setMessage(message);
            notification.setNotificationStatus(NotificationStatus.SENT);
            notification.setSentAt(now);
            repository.save(notification);
        }
    }
}