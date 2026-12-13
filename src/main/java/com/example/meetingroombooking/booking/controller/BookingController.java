package com.example.meetingroombooking.booking.controller;

import com.example.meetingroombooking.booking.dto.BookingResponse;
import com.example.meetingroombooking.booking.dto.CreateBookingRequest;
import com.example.meetingroombooking.booking.service.BookingService;
import com.example.meetingroombooking.common.dto.ApiResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResult<BookingResponse> create(@Valid @RequestBody CreateBookingRequest request) {
        return ApiResult.ok("Booking created", bookingService.create(request));
    }

    @GetMapping("/{id}")
    public ApiResult<BookingResponse> get(@PathVariable UUID id) {
        return ApiResult.ok(bookingService.get(id));
    }
}