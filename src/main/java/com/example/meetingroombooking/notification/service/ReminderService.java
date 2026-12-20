package com.example.meetingroombooking.notification.service;

import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.booking.entity.BookingParticipant;
import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.entity.ResponseStatus;
import com.example.meetingroombooking.booking.event.ParticipantsInvitedEvent.GuestContact;
import com.example.meetingroombooking.booking.repository.BookingParticipantRepository;
import com.example.meetingroombooking.booking.repository.BookingRepository;
import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.notification.entity.NotificationType;
import com.example.meetingroombooking.room.entity.MeetingRoom;
import com.example.meetingroombooking.user.entity.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Sends the "your booking starts soon" notifications. One run handles one batch of bookings. */
@Service
public class ReminderService {

    private final BookingRepository bookingRepository;
    private final BookingParticipantRepository participantRepository;
    private final NotificationService notifications;
    private final Duration lead;

    public ReminderService(BookingRepository bookingRepository,
                           BookingParticipantRepository participantRepository,
                           NotificationService notifications,
                           @Value("${app.reminders.lead-minutes:60}") long leadMinutes) {
        this.bookingRepository = bookingRepository;
        this.participantRepository = participantRepository;
        this.notifications = notifications;
        this.lead = Duration.ofMinutes(leadMinutes);
    }

    /** @return how many bookings were reminded */
    @Transactional
    public int sendDueReminders(int batchSize) {
        Instant now = Instant.now();
        List<Booking> due = bookingRepository.lockDueReminders(
                BookingStatus.CONFIRMED, now, now.plus(lead), PageRequest.of(0, batchSize));
        for (Booking booking : due) {
            remind(booking, now);
            booking.setReminderSentAt(now);
        }
        return due.size();
    }

    private void remind(Booking booking, Instant now) {
        MeetingRoom room = booking.getMeetingRoom();
        ZoneId zone = ZoneId.of(room.getBranch().getOrganization().getTimeZone());
        long minutes = Math.max(1, (Duration.between(now, booking.getStartTime()).getSeconds() + 59) / 60);
        String text = "Reminder: \"" + booking.getTitle() + "\" starts in " + minutes
                + (minutes == 1 ? " minute" : " minutes") + " in " + room.getRoomName()
                + " (" + BookingNotificationListener.when(booking, zone) + ").";

        List<User> users = new ArrayList<>();
        List<GuestContact> guests = new ArrayList<>();
        User organizer = booking.getUser();
        if (organizer.getStatus() == Status.ACTIVE) {
            users.add(organizer);
        }
        for (BookingParticipant participant : participantRepository.findByBookingWithUser(booking.getId())) {
            if (participant.getResponseStatus() == ResponseStatus.DECLINED) {
                continue;
            }
            User invited = participant.getUser();
            if (invited == null) {
                guests.add(new GuestContact(participant.getGuestName(), participant.getGuestEmail()));
            } else if (invited.getStatus() == Status.ACTIVE) {
                users.add(invited);
            }
        }

        notifications.notifyUsers(users, NotificationType.BOOKING_REMINDER, booking, "Booking reminder", text);
        notifications.emailGuests(guests, NotificationType.BOOKING_REMINDER, booking, "Booking reminder", text);
    }
}