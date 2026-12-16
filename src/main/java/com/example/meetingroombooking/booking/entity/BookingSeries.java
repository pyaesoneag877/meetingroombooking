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

import java.time.LocalDate;
import java.time.LocalTime;

@Getter
@Setter
@Entity
@Table(name = "booking_series")
public class BookingSeries extends BaseEntity {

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

    // local times in the series' time zone
    @Column(name = "start_time_of_day", nullable = false)
    private LocalTime startTimeOfDay;

    @Column(name = "end_time_of_day", nullable = false)
    private LocalTime endTimeOfDay;

    @Column(name = "series_start_date", nullable = false)
    private LocalDate seriesStartDate;

    @Column(name = "series_end_date", nullable = false)
    private LocalDate seriesEndDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "frequency", nullable = false, length = 20)
    private Frequency frequency;

    @Column(name = "interval_count", nullable = false)
    private int intervalCount = 1;

    // comma separated day names, e.g. "MONDAY,WEDNESDAY"; only used by WEEKLY series
    @Column(name = "days_of_week", length = 80)
    private String daysOfWeek;

    @Enumerated(EnumType.STRING)
    @Column(name = "booking_status", nullable = false, length = 20)
    private BookingStatus bookingStatus = BookingStatus.PENDING;

    @Column(name = "attendee_count", nullable = false)
    private int attendeeCount;

    @Column(name = "time_zone", nullable = false, length = 60)
    private String timeZone;
}