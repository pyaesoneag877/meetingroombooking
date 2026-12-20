package com.example.meetingroombooking.notification.service;

import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.booking.entity.BookingParticipant;
import com.example.meetingroombooking.booking.entity.BookingSeries;
import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.event.BookingCreatedEvent;
import com.example.meetingroombooking.booking.event.BookingRescheduledEvent;
import com.example.meetingroombooking.booking.event.BookingStatusChangedEvent;
import com.example.meetingroombooking.booking.event.ParticipantsInvitedEvent;
import com.example.meetingroombooking.booking.event.SeriesChangedEvent;
import com.example.meetingroombooking.booking.repository.BookingParticipantRepository;
import com.example.meetingroombooking.booking.repository.BookingRepository;
import com.example.meetingroombooking.booking.repository.BookingSeriesRepository;
import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.notification.entity.NotificationType;
import com.example.meetingroombooking.organization.entity.Organization;
import com.example.meetingroombooking.room.entity.MeetingRoom;
import com.example.meetingroombooking.user.entity.Role;
import com.example.meetingroombooking.user.entity.User;
import com.example.meetingroombooking.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import com.example.meetingroombooking.booking.entity.ResponseStatus;
import com.example.meetingroombooking.booking.event.ParticipantRespondedEvent;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Turns booking events into in-app notifications. The listeners run just before the booking's own
 * transaction commits, so the notifications are saved or lost together with the booking.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BookingNotificationListener {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);
    private static final List<Role> ADMIN_ROLES = List.of(Role.OWNER, Role.ADMIN);

    private final BookingRepository bookingRepository;
    private final BookingSeriesRepository seriesRepository;
    private final BookingParticipantRepository participantRepository;
    private final UserRepository userRepository;
    private final NotificationService notifications;

    private record Context(Booking booking, User organizer, String roomName, String when, UUID organizationId) {

        String label() {
            return "\"" + booking.getTitle() + "\"";
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onBookingCreated(BookingCreatedEvent event) {
        safely("booking created", () -> bookingRepository.findById(event.bookingId()).ifPresent(booking -> {
            // an admin's own booking is confirmed on the spot, so nobody has to be asked
            if (booking.getBookingStatus() != BookingStatus.PENDING) {
                return;
            }
            Context c = context(booking);
            notifications.notifyUsers(
                    without(admins(c.organizationId()), event.actorId()),
                    NotificationType.BOOKING_CREATED, booking, "Booking awaiting approval",
                    c.organizer().getName() + " requested " + c.roomName() + " for " + c.label()
                            + " on " + c.when() + ".");
        }));
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onStatusChanged(BookingStatusChangedEvent event) {
        if (event.to() != BookingStatus.CONFIRMED && event.to() != BookingStatus.CANCELLED) {
            return;
        }
        safely("booking status changed", () -> bookingRepository.findById(event.bookingId()).ifPresent(booking -> {
            Context c = context(booking);
            boolean byOrganizer = event.actorId() != null && event.actorId().equals(c.organizer().getId());

            if (event.to() == BookingStatus.CONFIRMED) {
                if (!byOrganizer) {
                    notifications.notifyUsers(List.of(c.organizer()), NotificationType.BOOKING_CONFIRMED, booking,
                            "Booking confirmed",
                            c.label() + " in " + c.roomName() + " on " + c.when() + " was approved.");
                }
                return;
            }
            notifyCancelled(event, c, byOrganizer);
        }));
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onRescheduled(BookingRescheduledEvent event) {
        safely("booking rescheduled", () -> bookingRepository.findById(event.bookingId()).ifPresent(booking -> {
            Context c = context(booking);
            User actor = actor(event.actorId());
            boolean byOrganizer = event.actorId() != null && event.actorId().equals(c.organizer().getId());
            String moved = c.label() + " was moved to " + c.roomName() + ", " + c.when() + ".";

            notifications.notifyUsers(without(participantUsers(booking), event.actorId()),
                    NotificationType.BOOKING_UPDATED, booking, "Booking updated", moved + " Please respond again.");

            notifications.emailGuests(guestContacts(booking), NotificationType.BOOKING_UPDATED, booking,
                    "Booking updated", moved + " Please respond again.");
            if (!byOrganizer) {
                notifications.notifyUsers(List.of(c.organizer()), NotificationType.BOOKING_UPDATED, booking,
                        "Booking rescheduled", nameOf(actor) + " rescheduled " + moved);
            }
            if (event.approvalReset()) {
                notifications.notifyUsers(
                        without(admins(c.organizationId()), event.actorId(), c.organizer().getId()),
                        NotificationType.BOOKING_UPDATED, booking, "Booking awaiting approval again",
                        c.organizer().getName() + " moved " + c.label() + " to " + c.roomName() + ", "
                                + c.when() + "; it needs approval again.");
            }
        }));
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onParticipantsInvited(ParticipantsInvitedEvent event) {
        safely("participants invited", () -> bookingRepository.findById(event.bookingId()).ifPresent(booking -> {
            Context c = context(booking);
            String invitation = c.organizer().getName() + " invited you to " + c.label() + " in "
                    + c.roomName() + " on " + c.when() + ".";
            List<User> invited = userRepository.findAllById(event.userIds()).stream()
                    .filter(user -> user.getStatus() == Status.ACTIVE)
                    .toList();

            notifications.notifyUsers(without(invited, event.actorId()), NotificationType.PARTICIPANT_INVITED,
                    booking, "You were invited to a booking", invitation);
            // guests have no account, so they only get the email
            notifications.emailGuests(event.guests(), NotificationType.PARTICIPANT_INVITED, booking,
                    "You were invited to a booking", invitation);
        }));
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onSeriesChanged(SeriesChangedEvent event) {
        safely("series changed", () -> seriesRepository.findById(event.seriesId()).ifPresent(series -> {
            User organizer = series.getUser();
            String roomName = series.getMeetingRoom().getRoomName();
            UUID organizationId = series.getMeetingRoom().getBranch().getOrganization().getId();
            // the notification points at the first occurrence; the booking itself knows its series
            Booking first = bookingRepository.findByBookingSeriesIdOrderByStartTimeAsc(series.getId())
                    .stream().findFirst().orElse(null);
            boolean byOrganizer = event.actorId() != null && event.actorId().equals(organizer.getId());
            String count = event.occurrences() + " occurrence" + (event.occurrences() == 1 ? "" : "s");
            String label = "\"" + series.getTitle() + "\"";

            switch (event.kind()) {
                case CREATED -> {
                    if (series.getBookingStatus() != BookingStatus.PENDING) {
                        return;
                    }
                    notifications.notifyUsers(without(admins(organizationId), event.actorId()),
                            NotificationType.BOOKING_CREATED, first, "Recurring booking awaiting approval",
                            organizer.getName() + " requested " + label + " in " + roomName + ": " + count + ", "
                                    + series.getFrequency().name().toLowerCase(Locale.ROOT) + ", from "
                                    + series.getSeriesStartDate().format(DATE) + " at "
                                    + series.getStartTimeOfDay().format(TIME) + " (" + series.getTimeZone() + ").");
                }
                case CONFIRMED -> {
                    if (!byOrganizer) {
                        notifications.notifyUsers(List.of(organizer), NotificationType.BOOKING_CONFIRMED, first,
                                "Recurring booking confirmed",
                                label + " in " + roomName + " was approved (" + count + ").");
                    }
                }
                case CANCELLED -> {
                    if (!byOrganizer) {
                        notifications.notifyUsers(List.of(organizer), NotificationType.BOOKING_CANCELLED, first,
                                "Recurring booking cancelled",
                                label + " in " + roomName + " was cancelled by " + nameOf(actor(event.actorId()))
                                        + " (" + count + ")." + reasonText(event.reason()));
                    }
                }
            }
        }));
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onParticipantResponded(ParticipantRespondedEvent event) {
        safely("participant responded", () -> bookingRepository.findById(event.bookingId()).ifPresent(booking -> {
            Context c = context(booking);
            if (c.organizer().getStatus() != Status.ACTIVE) {
                return;
            }
            String verb = event.response() == ResponseStatus.ACCEPTED ? "accepted" : "declined";
            notifications.notifyUsers(List.of(c.organizer()), NotificationType.PARTICIPANT_RESPONDED, booking,
                    "Invitation " + verb,
                    event.responderName() + " " + verb + " your invitation to " + c.label()
                            + " (" + c.when() + ").");
        }));
    }


    private void notifyCancelled(BookingStatusChangedEvent event, Context c, boolean byOrganizer) {
        Booking booking = c.booking();
        List<User> invitedUsers = participantUsers(booking);
        List<ParticipantsInvitedEvent.GuestContact> guests = guestContacts(booking);

        if (event.actorId() == null) {
            // the system cancelled it because nobody approved it before it started
            String text = c.label() + " on " + c.when() + " was cancelled because it was not approved in time.";
            notifications.notifyUsers(List.of(c.organizer()), NotificationType.BOOKING_CANCELLED, booking,
                    "Booking expired", text);
            notifications.notifyUsers(invitedUsers, NotificationType.BOOKING_CANCELLED, booking,
                    "Booking cancelled", text);
            notifications.emailGuests(guests, NotificationType.BOOKING_CANCELLED, booking,
                    "Booking cancelled", text);
            return;
        }

        String actorName = nameOf(actor(event.actorId()));
        if (!byOrganizer) {
            boolean rejected = event.from() == BookingStatus.PENDING;
            notifications.notifyUsers(List.of(c.organizer()), NotificationType.BOOKING_CANCELLED, booking,
                    rejected ? "Booking rejected" : "Booking cancelled",
                    c.label() + " in " + c.roomName() + " on " + c.when() + " was "
                            + (rejected ? "rejected" : "cancelled") + " by " + actorName + "."
                            + reasonText(event.reason()));
        }
        String cancelled = actorName + " cancelled " + c.label() + " (" + c.when() + ")."
                + reasonText(event.reason());
        notifications.notifyUsers(without(invitedUsers, event.actorId()), NotificationType.BOOKING_CANCELLED,
                booking, "Booking cancelled", cancelled);
        notifications.emailGuests(guests, NotificationType.BOOKING_CANCELLED, booking,
                "Booking cancelled", cancelled);
    }

    // ---------- helpers ----------

    private Context context(Booking booking) {
        MeetingRoom room = booking.getMeetingRoom();
        Organization organization = room.getBranch().getOrganization();
        ZoneId zone = ZoneId.of(organization.getTimeZone());
        return new Context(booking, booking.getUser(), room.getRoomName(), when(booking, zone), organization.getId());
    }

    static String when(Booking booking, ZoneId zone) {
        ZonedDateTime start = booking.getStartTime().atZone(zone);
        ZonedDateTime end = booking.getEndTime().atZone(zone);
        return start.format(DATE) + " " + start.format(TIME) + "-" + end.format(TIME) + " (" + zone.getId() + ")";
    }

    private List<User> admins(UUID organizationId) {
        return userRepository.findByOrganizationIdAndRoleInAndStatus(organizationId, ADMIN_ROLES, Status.ACTIVE);
    }

    private List<User> participantUsers(Booking booking) {
        return participantRepository.findByBookingWithUser(booking.getId()).stream()
                .map(BookingParticipant::getUser)
                .filter(Objects::nonNull)
                .filter(user -> user.getStatus() == Status.ACTIVE)
                .toList();
    }

    private List<ParticipantsInvitedEvent.GuestContact> guestContacts(Booking booking) {
        return participantRepository.findByBookingWithUser(booking.getId()).stream()
                .filter(participant -> participant.getUser() == null)
                .map(participant -> new ParticipantsInvitedEvent.GuestContact(
                        participant.getGuestName(), participant.getGuestEmail()))
                .toList();
    }

    private User actor(UUID actorId) {
        return actorId == null ? null : userRepository.findById(actorId).orElse(null);
    }

    private static String nameOf(User user) {
        return user == null ? "An administrator" : user.getName();
    }

    private static String reasonText(String reason) {
        return reason == null || reason.isBlank() ? "" : " Reason: " + reason;
    }

    // nobody is told about what they just did themselves; a null id (the system) excludes nobody
    private static List<User> without(Collection<User> users, UUID... excludedIds) {
        Set<UUID> skip = new HashSet<>(Arrays.asList(excludedIds));
        return users.stream().filter(user -> !skip.contains(user.getId())).toList();
    }

    // a bug in the notification code must never stop a booking from being saved
    private void safely(String what, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            log.error("Could not create the notifications for: {}", what, ex);
        }
    }
}