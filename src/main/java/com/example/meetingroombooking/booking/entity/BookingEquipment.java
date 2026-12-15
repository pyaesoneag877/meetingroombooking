package com.example.meetingroombooking.booking.entity;

import com.example.meetingroombooking.common.entity.BaseEntity;
import com.example.meetingroombooking.room.entity.MeetingRoomEquipment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "booking_equipment")
public class BookingEquipment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meeting_room_equipment_id", nullable = false)
    private MeetingRoomEquipment equipment;

    @Column(name = "quantity", nullable = false)
    private int quantity;
}