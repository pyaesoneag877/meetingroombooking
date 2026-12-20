package com.example.meetingroombooking.notification.email;

public interface EmailSender {

    /** @throws EmailSendException when the email could not be handed over to the mail server */
    void send(EmailMessage message);
}