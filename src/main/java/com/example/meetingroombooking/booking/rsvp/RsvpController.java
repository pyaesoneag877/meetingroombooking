package com.example.meetingroombooking.booking.rsvp;

import com.example.meetingroombooking.common.dto.ApiResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public endpoints (no login): the signed link in the email is the only credential. */
@RestController
@RequestMapping("/api/v1/rsvp")
@RequiredArgsConstructor
public class RsvpController {

    private final RsvpService rsvpService;
    private final RsvpRateLimitGuard rateLimitGuard;

    @GetMapping("/{token}")
    public ApiResult<RsvpInvitationResponse> view(@PathVariable String token, HttpServletRequest request) {
        rateLimitGuard.check(request);
        return ApiResult.ok(rsvpService.view(token));
    }

    @PutMapping("/{token}")
    public ApiResult<RsvpInvitationResponse> respond(@PathVariable String token,
                                                     @Valid @RequestBody RsvpRespondRequest body,
                                                     HttpServletRequest request) {
        rateLimitGuard.check(request);
        return ApiResult.ok("Response saved", rsvpService.respond(token, body.response()));
    }
}