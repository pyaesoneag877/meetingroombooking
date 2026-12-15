package com.example.meetingroombooking.booking.controller;

import com.example.meetingroombooking.booking.dto.AddParticipantsRequest;
import com.example.meetingroombooking.booking.dto.ParticipantResponse;
import com.example.meetingroombooking.booking.dto.RespondRequest;
import com.example.meetingroombooking.booking.service.BookingParticipantService;
import com.example.meetingroombooking.common.dto.ApiResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/bookings/{bookingId}/participants")
@RequiredArgsConstructor
public class BookingParticipantController {

    private final BookingParticipantService participantService;

    @GetMapping
    public ApiResult<List<ParticipantResponse>> list(@PathVariable UUID bookingId) {
        return ApiResult.ok(participantService.list(bookingId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResult<List<ParticipantResponse>> add(@PathVariable UUID bookingId,
                                                    @Valid @RequestBody AddParticipantsRequest request) {
        return ApiResult.ok("Participants invited", participantService.add(bookingId, request));
    }

    @DeleteMapping("/{participantId}")
    public ApiResult<Void> remove(@PathVariable UUID bookingId, @PathVariable UUID participantId) {
        participantService.remove(bookingId, participantId);
        return ApiResult.message("Participant removed");
    }

    @PutMapping("/me/response")
    public ApiResult<ParticipantResponse> respond(@PathVariable UUID bookingId,
                                                  @Valid @RequestBody RespondRequest request) {
        return ApiResult.ok("Response saved", participantService.respond(bookingId, request.response()));
    }
}