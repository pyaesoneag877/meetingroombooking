package com.example.meetingroombooking.booking.controller;

import com.example.meetingroombooking.booking.dto.*;
import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.service.BookingLifecycleService;
import com.example.meetingroombooking.booking.service.BookingQueryService;
import com.example.meetingroombooking.booking.service.BookingRescheduleService;
import com.example.meetingroombooking.booking.service.BookingService;
import com.example.meetingroombooking.common.dto.ApiResult;
import com.example.meetingroombooking.common.dto.PageResponse;
import com.example.meetingroombooking.common.security.IsAdmin;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;
    private final BookingLifecycleService lifecycleService;
    private final BookingRescheduleService rescheduleService;
    private final BookingQueryService queryService;

    @GetMapping
    public ApiResult<PageResponse<BookingResponse>> list(
            @RequestParam(name = "scope", defaultValue = "MINE") BookingScope scope,
            @RequestParam(name = "status", required = false) List<BookingStatus> status,
            @RequestParam(name = "roomId", required = false) UUID roomId,
            @RequestParam(name = "branchId", required = false) UUID branchId,
            @RequestParam(name = "dateFrom", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(name = "dateTo", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(name = "timing", required = false) BookingTiming timing,
            @RequestParam(name = "q", required = false) String search,
            @RequestParam(name = "userId", required = false) UUID userId,
            @PageableDefault(size = 20, sort = "startTime", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResult.ok(PageResponse.from(queryService.list(
                scope, status, roomId, branchId, dateFrom, dateTo, timing, search, userId, pageable)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResult<BookingResponse> create(@Valid @RequestBody CreateBookingRequest request) {
        return ApiResult.ok("Booking created", bookingService.create(request));
    }

    @GetMapping("/{id}")
    public ApiResult<BookingResponse> get(@PathVariable UUID id) {
        return ApiResult.ok(bookingService.get(id));
    }

    @GetMapping("/{id}/history")
    public ApiResult<List<BookingHistoryResponse>> history(@PathVariable UUID id) {
        return ApiResult.ok(bookingService.history(id));
    }

    @PostMapping("/{id}/confirm")
    @IsAdmin
    public ApiResult<BookingResponse> confirm(@PathVariable UUID id) {
        return ApiResult.ok("Booking confirmed", lifecycleService.confirm(id));
    }

    @PostMapping("/{id}/reject")
    @IsAdmin
    public ApiResult<BookingResponse> reject(@PathVariable UUID id,
                                             @Valid @RequestBody RejectBookingRequest request) {
        return ApiResult.ok("Booking rejected", lifecycleService.reject(id, request.reason()));
    }

    @PostMapping("/{id}/cancel")
    public ApiResult<BookingResponse> cancel(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) CancelBookingRequest request) {
        return ApiResult.ok("Booking cancelled",
                lifecycleService.cancel(id, request == null ? null : request.reason()));
    }

    @PostMapping("/{id}/complete")
    @IsAdmin
    public ApiResult<BookingResponse> complete(@PathVariable UUID id) {
        return ApiResult.ok("Booking completed", lifecycleService.markCompleted(id));
    }

    @PostMapping("/{id}/no-show")
    @IsAdmin
    public ApiResult<BookingResponse> noShow(@PathVariable UUID id) {
        return ApiResult.ok("Booking marked as no-show", lifecycleService.markNoShow(id));
    }

    @PutMapping("/{id}")
    public ApiResult<BookingResponse> reschedule(@PathVariable UUID id,
                                                 @Valid @RequestBody UpdateBookingRequest request) {
        return ApiResult.ok("Booking updated", rescheduleService.reschedule(id, request));
    }
}