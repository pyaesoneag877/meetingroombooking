package com.example.meetingroombooking.platform;

import com.example.meetingroombooking.common.exception.TooManyRequestsException;
import com.example.meetingroombooking.common.exception.UnauthorizedException;
import com.example.meetingroombooking.common.security.FixedWindowRateLimiter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;

/** Decides whether a call carries the developer's platform key. No key configured means the platform API is off. */
@Component
public class PlatformKeyGuard {

    static final int MIN_KEY_LENGTH = 32;

    // null while no key is configured
    private final byte[] expectedDigest;
    private final FixedWindowRateLimiter failures;

    public PlatformKeyGuard(@Value("${app.platform.api-key:}") String apiKey,
                            @Value("${app.platform.max-failures-per-minute:10}") int maxFailuresPerMinute) {
        if (apiKey == null || apiKey.isBlank()) {
            this.expectedDigest = null;
        } else if (apiKey.length() < MIN_KEY_LENGTH) {
            throw new IllegalStateException(
                    "app.platform.api-key must be at least " + MIN_KEY_LENGTH + " characters long");
        } else {
            this.expectedDigest = sha256(apiKey);
        }
        this.failures = new FixedWindowRateLimiter(
                maxFailuresPerMinute, Duration.ofMinutes(1), System::currentTimeMillis);
    }

    public void require(String clientAddress, String providedKey) {
        if (expectedDigest == null) {
            throw new UnauthorizedException("The platform API is not enabled");
        }
        // digests are compared, so the time it takes does not depend on how much of the key was guessed
        boolean valid = providedKey != null && MessageDigest.isEqual(expectedDigest, sha256(providedKey));
        if (valid) {
            return;
        }
        if (!failures.tryAcquire(clientAddress)) {
            throw new TooManyRequestsException();
        }
        throw new UnauthorizedException("Invalid platform key");
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }
}