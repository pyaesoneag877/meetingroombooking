package com.example.meetingroombooking.booking.controller;

import com.example.meetingroombooking.booking.dto.BookingSeriesResponse;
import com.example.meetingroombooking.booking.dto.CancelBookingRequest;
import com.example.meetingroombooking.booking.dto.CreateBookingSeriesRequest;
import com.example.meetingroombooking.booking.dto.CreateSeriesResponse;
import com.example.meetingroombooking.booking.dto.SeriesActionResponse;
import com.example.meetingroombooking.booking.service.BookingSeriesService;
import com.example.meetingroombooking.common.dto.ApiResult;
import com.example.meetingroombooking.common.security.IsAdmin;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/booking-series")
@RequiredArgsConstructor
public class BookingSeriesController {

    private final BookingSeriesService seriesService;

    @PostMapping
    public ResponseEntity<ApiResult<CreateSeriesResponse>> create(
            @Valid @RequestBody CreateBookingSeriesRequest request) {
        CreateSeriesResponse result = seriesService.create(request);
        if (result.dryRun()) {
            return ResponseEntity.ok(ApiResult.ok("Preview only, nothing was created", result));
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResult.ok("Series created", result));
    }

    @GetMapping("/{id}")
    public ApiResult<BookingSeriesResponse> get(@PathVariable UUID id) {
        return ApiResult.ok(seriesService.get(id));
    }

    @PostMapping("/{id}/cancel")
    public ApiResult<SeriesActionResponse> cancel(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) CancelBookingRequest request) {
        return ApiResult.ok("Series cancelled", seriesService.cancel(id, request == null ? null : request.reason()));
    }

    @PostMapping("/{id}/confirm")
    @IsAdmin
    public ApiResult<SeriesActionResponse> confirm(@PathVariable UUID id) {
        return ApiResult.ok("Series confirmed", seriesService.confirm(id));
    }
}