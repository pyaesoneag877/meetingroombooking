package com.example.meetingroombooking.support;

import com.example.meetingroombooking.notification.email.EmailMessage;
import com.example.meetingroombooking.notification.email.EmailSendException;
import com.example.meetingroombooking.notification.email.EmailSender;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
@Profile("test")
public class FakeEmailSender implements EmailSender {

    private final List<EmailMessage> sent = new CopyOnWriteArrayList<>();
    private volatile boolean failing;

    @Override
    public void send(EmailMessage message) {
        if (failing) {
            throw new EmailSendException("simulated SMTP outage", null);
        }
        sent.add(message);
    }

    /** While on, every send fails, like an unreachable mail server. */
    public void setFailing(boolean failing) {
        this.failing = failing;
    }

    public void reset() {
        sent.clear();
        failing = false;
    }

    public List<EmailMessage> all() {
        return List.copyOf(sent);
    }

    public List<EmailMessage> sentTo(String email) {
        return sent.stream().filter(message -> message.to().equalsIgnoreCase(email)).toList();
    }
}