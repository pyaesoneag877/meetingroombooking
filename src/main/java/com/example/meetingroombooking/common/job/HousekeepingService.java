package com.example.meetingroombooking.common.job;

import com.example.meetingroombooking.auth.repository.RefreshTokenRepository;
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

    @Transactional
    public int purgeExpiredRefreshTokens() {
        if (!jobLock.tryLock(JobLock.TOKEN_CLEANUP)) {
            return 0;
        }
        return refreshTokenRepository.deleteExpiredBefore(Instant.now().minus(GRACE));
    }

    /** Read notifications older than the retention period are no use to anybody; unread ones are always kept. */
    @Transactional
    public int purgeReadNotifications() {
        if (!jobLock.tryLock(JobLock.NOTIFICATION_CLEANUP)) {
            return 0;
        }
        return notificationRepository.deleteReadBefore(Instant.now().minus(NOTIFICATION_RETENTION));
    }
}