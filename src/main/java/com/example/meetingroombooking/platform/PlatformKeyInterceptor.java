package com.example.meetingroombooking.platform;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
@RequiredArgsConstructor
public class PlatformKeyInterceptor implements HandlerInterceptor {

    public static final String HEADER = "X-Platform-Key";

    private final PlatformKeyGuard guard;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        guard.require(request.getRemoteAddr(), request.getHeader(HEADER));
        return true;
    }
}