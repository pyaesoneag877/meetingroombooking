package com.example.meetingroombooking.booking.rsvp;

import com.example.meetingroombooking.common.exception.TooManyRequestsException;
import com.example.meetingroombooking.common.security.FixedWindowRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class RsvpRateLimitGuard {

    private final FixedWindowRateLimiter limiter;

    public RsvpRateLimitGuard(@Value("${app.rsvp.rate-limit-per-minute:30}") int perMinute) {
        this.limiter = new FixedWindowRateLimiter(perMinute, Duration.ofMinutes(1), System::currentTimeMillis);
    }

    public void check(HttpServletRequest request) {
        if (!limiter.tryAcquire(request.getRemoteAddr())) {
            throw new TooManyRequestsException();
        }
    }
}