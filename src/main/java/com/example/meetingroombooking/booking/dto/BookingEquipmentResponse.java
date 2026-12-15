package com.example.meetingroombooking.booking.dto;

import com.example.meetingroombooking.booking.entity.BookingEquipment;

import java.util.UUID;

public record BookingEquipmentResponse(UUID equipmentId, String equipmentName, String icon, int quantity) {

    public static BookingEquipmentResponse from(BookingEquipment item) {
        return new BookingEquipmentResponse(
                item.getEquipment().getId(),
                item.getEquipment().getEquipmentName(),
                item.getEquipment().getIcon(),
                item.getQuantity());
    }
}