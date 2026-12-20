package com.example.meetingroombooking.notification.email;

import com.example.meetingroombooking.notification.entity.Notification;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/** Turns a stored email notification into the message that is sent. */
@Component
public class EmailComposer {

    private final String frontendUrl;
    private final GuestLinkResolver guestLinks;

    public EmailComposer(@Value("${app.frontend-url}") String frontendUrl, GuestLinkResolver guestLinks) {
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
        this.guestLinks = guestLinks;
    }

    public EmailMessage compose(Notification notification) {
        String name = notification.getRecipientName() == null || notification.getRecipientName().isBlank()
                ? "there" : notification.getRecipientName().trim();
        String message = notification.getMessage() == null ? "" : notification.getMessage();
        // an outside guest has no account, so there is nothing to open for them yet
        boolean forUser = notification.getUser() != null && notification.getBooking() != null;
        String link = forUser
                ? frontendUrl + "/bookings/" + notification.getBooking().getId()
                : guestLinks.linkFor(notification);
        String linkLabel = forUser ? "View the booking" : "Respond to the invitation";

        StringBuilder text = new StringBuilder("Hello ").append(name).append(",\n\n").append(message).append('\n');
        if (link != null) {
            text.append('\n').append(linkLabel).append(": ").append(link).append('\n');
        }
        text.append("\n--\nMeeting Room Booking\n");

        StringBuilder html = new StringBuilder("<!DOCTYPE html><html><body style=\"font-family:Arial,sans-serif;color:#222;\">")
                .append("<p>Hello ").append(escape(name)).append(",</p>")
                .append("<p>").append(escape(message).replace("\n", "<br>")).append("</p>");
        if (link != null) {
            html.append("<p><a href=\"").append(escape(link)).append("\">").append(linkLabel).append("</a></p>");
        }
        html.append("<hr><p style=\"color:#888;font-size:12px;\">Meeting Room Booking</p></body></html>");

        return new EmailMessage(notification.getRecipientEmail(), name,
                oneLine(notification.getTitle()), text.toString(), html.toString());
    }

    private static String escape(String value) {
        return HtmlUtils.htmlEscape(value);
    }

    // a line break in a subject would let somebody add mail headers
    private static String oneLine(String value) {
        return value == null ? "" : value.replaceAll("[\\r\\n]+", " ").trim();
    }
}