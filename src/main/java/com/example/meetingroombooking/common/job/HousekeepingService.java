package com.example.meetingroombooking.common.job;

import com.example.meetingroombooking.auth.repository.RefreshTokenRepository;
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

    @Transactional
    public int purgeExpiredRefreshTokens() {
        if (!jobLock.tryLock(JobLock.TOKEN_CLEANUP)) {
            return 0;
        }
        return refreshTokenRepository.deleteExpiredBefore(Instant.now().minus(GRACE));
    }
}