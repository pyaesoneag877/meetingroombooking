package com.example.meetingroombooking.booking.controller;

import com.example.meetingroombooking.booking.dto.BookingEquipmentResponse;
import com.example.meetingroombooking.booking.dto.ReplaceBookingEquipmentRequest;
import com.example.meetingroombooking.booking.service.BookingEquipmentService;
import com.example.meetingroombooking.common.dto.ApiResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/bookings/{bookingId}/equipments")
@RequiredArgsConstructor
public class BookingEquipmentController {

    private final BookingEquipmentService equipmentService;

    @GetMapping
    public ApiResult<List<BookingEquipmentResponse>> list(@PathVariable UUID bookingId) {
        return ApiResult.ok(equipmentService.list(bookingId));
    }

    @PutMapping
    public ApiResult<List<BookingEquipmentResponse>> replace(@PathVariable UUID bookingId,
                                                             @Valid @RequestBody ReplaceBookingEquipmentRequest request) {
        return ApiResult.ok("Equipment saved", equipmentService.replace(bookingId, request.equipment()));
    }
}