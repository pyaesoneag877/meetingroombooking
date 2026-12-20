package com.example.meetingroombooking.booking.entity;

import com.example.meetingroombooking.common.entity.BaseEntity;
import com.example.meetingroombooking.room.entity.MeetingRoom;
import com.example.meetingroombooking.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "booking")
public class Booking extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meeting_room_id", nullable = false)
    private MeetingRoom meetingRoom;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "purpose", columnDefinition = "text")
    private String purpose;

    @Column(name = "start_time", nullable = false)
    private Instant startTime;

    @Column(name = "end_time", nullable = false)
    private Instant endTime;

    @Column(name = "attendee_count", nullable = false)
    private int attendeeCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "booking_status", nullable = false, length = 20)
    private BookingStatus bookingStatus = BookingStatus.PENDING;

    @Column(name = "cancellation_reason", columnDefinition = "text")
    private String cancellationReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_series_id")
    private BookingSeries bookingSeries;

    // true once this occurrence has been moved or cancelled on its own
    @Column(name = "is_exception", nullable = false)
    private boolean seriesException;

    // when the "starting soon" reminder was sent; cleared when the booking is moved
    @Column(name = "reminder_sent_at")
    private Instant reminderSentAt;
}