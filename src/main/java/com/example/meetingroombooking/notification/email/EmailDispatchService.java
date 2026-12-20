package com.example.meetingroombooking.notification.email;

import com.example.meetingroombooking.notification.entity.Channel;
import com.example.meetingroombooking.notification.entity.Notification;
import com.example.meetingroombooking.notification.entity.NotificationStatus;
import com.example.meetingroombooking.notification.repository.NotificationRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Sends the emails waiting in the outbox, one at a time, each in a transaction of its own. */
@Slf4j
@Service
public class EmailDispatchService {

    public static final int MAX_ATTEMPTS = 5;
    private static final Duration RETRY_DELAY = Duration.ofMinutes(2);

    private enum Outcome {
        NONE,
        SENT,
        FAILED
    }

    private final NotificationRepository repository;
    private final EmailSender emailSender;
    private final EmailComposer composer;
    private final TransactionTemplate transactionTemplate;

    public EmailDispatchService(NotificationRepository repository, EmailSender emailSender,
                                EmailComposer composer, PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.emailSender = emailSender;
        this.composer = composer;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /** @return how many emails were sent successfully */
    public int dispatchPending(int maxEmails) {
        int sent = 0;
        for (int i = 0; i < maxEmails; i++) {
            Outcome outcome = transactionTemplate.execute(status -> sendNext());
            if (outcome == null || outcome == Outcome.NONE) {
                break;
            }
            if (outcome == Outcome.SENT) {
                sent++;
            }
        }
        return sent;
    }

    private Outcome sendNext() {
        List<Notification> due = repository.lockDueEmails(Channel.EMAIL, MAX_ATTEMPTS,
                NotificationStatus.PENDING, NotificationStatus.FAILED,
                Instant.now().minus(RETRY_DELAY), PageRequest.of(0, 1));
        if (due.isEmpty()) {
            return Outcome.NONE;
        }
        Notification notification = due.get(0);
        try {
            emailSender.send(composer.compose(notification));
            notification.setNotificationStatus(NotificationStatus.SENT);
            notification.setSentAt(Instant.now());
            notification.setLastError(null);
            return Outcome.SENT;
        } catch (RuntimeException ex) {
            notification.setAttempts(notification.getAttempts() + 1);
            notification.setNotificationStatus(NotificationStatus.FAILED);
            notification.setLastError(truncate(ex.getMessage()));
            if (notification.getAttempts() >= MAX_ATTEMPTS) {
                log.error("Giving up on email {} to {} after {} attempts: {}", notification.getId(),
                        notification.getRecipientEmail(), MAX_ATTEMPTS, ex.getMessage());
            }
            return Outcome.FAILED;
        }
    }

    private static String truncate(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= 500 ? text : text.substring(0, 500);
    }
}