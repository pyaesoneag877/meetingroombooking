package com.example.meetingroombooking.common.job;

import com.example.meetingroombooking.auth.repository.RefreshTokenRepository;
import com.example.meetingroombooking.notification.entity.Channel;
import com.example.meetingroombooking.notification.entity.NotificationStatus;
import com.example.meetingroombooking.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class HousekeepingService {

    // expired tokens are kept for a day first, so a late "token expired" answer still has something to refer to
    private static final Duration GRACE = Duration.ofDays(1);

    private final RefreshTokenRepository refreshTokenRepository;
    private final JobLock jobLock;

    private static final Duration NOTIFICATION_RETENTION = Duration.ofDays(90);
    private final NotificationRepository notificationRepository;
    private static final Duration SENT_EMAIL_RETENTION = Duration.ofDays(30);
    private static final Duration FAILED_EMAIL_RETENTION = Duration.ofDays(90);

    @Transactional
    public int purgeExpiredRefreshTokens() {
        if (!jobLock.tryLock(JobLock.TOKEN_CLEANUP)) {
            return 0;
        }
        return refreshTokenRepository.deleteExpiredBefore(Instant.now().minus(GRACE));
    }

    /** Read notifications and delivered emails are only kept for a while; unread and unsent ones always stay. */
    @Transactional
    public int purgeReadNotifications() {
        if (!jobLock.tryLock(JobLock.NOTIFICATION_CLEANUP)) {
            return 0;
        }
        Instant now = Instant.now();
        int removed = notificationRepository.deleteReadBefore(now.minus(NOTIFICATION_RETENTION));
        removed += notificationRepository.deleteStale(
                Channel.EMAIL, NotificationStatus.SENT, now.minus(SENT_EMAIL_RETENTION));
        removed += notificationRepository.deleteStale(
                Channel.EMAIL, NotificationStatus.FAILED, now.minus(FAILED_EMAIL_RETENTION));
        return removed;
    }
}