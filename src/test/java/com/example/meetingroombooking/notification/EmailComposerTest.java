package com.example.meetingroombooking.notification;

import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.notification.email.EmailComposer;
import com.example.meetingroombooking.notification.email.EmailMessage;
import com.example.meetingroombooking.notification.entity.Channel;
import com.example.meetingroombooking.notification.entity.Notification;
import com.example.meetingroombooking.notification.entity.NotificationType;
import com.example.meetingroombooking.user.entity.User;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmailComposerTest {
    private final EmailComposer composer = new EmailComposer("http://localhost:5173/", notification -> null);

    private Notification notification(String name, String title, String message, boolean forUser) {
        Notification notification = new Notification();
        notification.setNotificationType(NotificationType.BOOKING_CONFIRMED);
        notification.setChannel(Channel.EMAIL);
        notification.setRecipientEmail("someone@example.com");
        notification.setRecipientName(name);
        notification.setTitle(title);
        notification.setMessage(message);
        Booking booking = new Booking();
        booking.setId(UUID.fromString("11111111-2222-3333-4444-555555555555"));
        notification.setBooking(booking);
        if (forUser) {
            notification.setUser(new User());
        }
        return notification;
    }

    @Test
    void anEmailToAUser_greetsThemAndLinksToTheBooking() {
        EmailMessage mail = composer.compose(notification("Aye", "Booking confirmed", "It was approved.", true));

        assertEquals("someone@example.com", mail.to());
        assertEquals("Booking confirmed", mail.subject());
        assertTrue(mail.text().startsWith("Hello Aye,"));
        assertTrue(mail.text().contains("It was approved."));
        // the trailing slash of the configured address does not end up doubled
        assertTrue(mail.text().contains("http://localhost:5173/bookings/11111111-2222-3333-4444-555555555555"));
        assertTrue(mail.html().contains("href=\"http://localhost:5173/bookings/11111111-2222-3333-4444-555555555555\""));
    }

    @Test
    void anEmailToAGuest_hasNoLink() {
        EmailMessage mail = composer.compose(notification("Visitor", "Invitation", "You are invited.", false));

        assertTrue(mail.text().startsWith("Hello Visitor,"));
        assertFalse(mail.text().contains("/bookings/"));
        assertFalse(mail.html().contains("<a "));
    }

    @Test
    void userSuppliedTextIsEscapedAndTheSubjectStaysOneLine() {
        EmailMessage mail = composer.compose(notification(
                "<b>Evil</b>", "Hi\r\nBcc: evil@example.com", "<script>alert(1)</script> & more", true));

        assertFalse(mail.subject().contains("\r"));
        assertFalse(mail.subject().contains("\n"));
        assertEquals("Hi Bcc: evil@example.com", mail.subject());
        assertFalse(mail.html().contains("<script>"));
        assertTrue(mail.html().contains("&lt;script&gt;alert(1)&lt;/script&gt; &amp; more"));
        assertFalse(mail.html().contains("<b>Evil</b>"));
        assertTrue(mail.html().contains("&lt;b&gt;Evil&lt;/b&gt;"));
    }

    @Test
    void anEmailToAGuest_withAnAnswerLink_offersIt() {
        EmailComposer withLinks = new EmailComposer("http://localhost:5173/",
                notification -> "http://localhost:5173/rsvp/abc.def");
        EmailMessage mail = withLinks.compose(notification("Visitor", "Invitation", "You are invited.", false));

        assertTrue(mail.text().contains("Respond to the invitation: http://localhost:5173/rsvp/abc.def"));
        assertTrue(mail.html().contains("href=\"http://localhost:5173/rsvp/abc.def\""));
        assertFalse(mail.text().contains("/bookings/"));
    }
}