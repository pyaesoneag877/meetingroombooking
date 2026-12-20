package com.example.meetingroombooking.booking.repository;

import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.booking.entity.BookingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.QueryHints;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID>, JpaSpecificationExecutor<Booking> {

    Optional<Booking> findByIdAndMeetingRoomBranchOrganizationId(UUID id, UUID organizationId);

    @Query("select count(b) > 0 from Booking b where b.meetingRoom.id = :roomId "
            + "and b.bookingStatus in :statuses and b.startTime < :end and b.endTime > :start")
    boolean existsOverlap(@Param("roomId") UUID roomId,
                          @Param("start") Instant start,
                          @Param("end") Instant end,
                          @Param("statuses") Collection<BookingStatus> statuses);

    @Query("select count(b) > 0 from Booking b where b.meetingRoom.id = :roomId and b.id <> :excludeId "
            + "and b.bookingStatus in :statuses and b.startTime < :end and b.endTime > :start")
    boolean existsOverlapExcluding(@Param("roomId") UUID roomId,
                                   @Param("excludeId") UUID excludeId,
                                   @Param("start") Instant start,
                                   @Param("end") Instant end,
                                   @Param("statuses") Collection<BookingStatus> statuses);

    @Query("select count(b) > 0 from Booking b where b.meetingRoom.id = :roomId "
            + "and b.bookingStatus in :statuses and b.endTime > :now")
    boolean existsUpcoming(@Param("roomId") UUID roomId,
                           @Param("statuses") Collection<BookingStatus> statuses,
                           @Param("now") Instant now);

    List<Booking> findByBookingSeriesIdOrderByStartTimeAsc(UUID seriesId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.bookingStatus = :status and b.endTime <= :now "
            + "order by b.startTime asc, b.id asc")
    List<Booking> lockEnded(@Param("status") BookingStatus status,
                            @Param("now") Instant now,
                            Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.bookingStatus = :status and b.startTime <= :now "
            + "order by b.startTime asc, b.id asc")
    List<Booking> lockStarted(@Param("status") BookingStatus status,
                              @Param("now") Instant now,
                              Pageable pageable);

    /** Confirmed bookings starting inside the window that were not reminded yet; rows another server holds are skipped. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("select b from Booking b where b.bookingStatus = :status and b.reminderSentAt is null "
            + "and b.startTime > :now and b.startTime <= :windowEnd order by b.startTime asc, b.id asc")
    List<Booking> lockDueReminders(@Param("status") BookingStatus status,
                                   @Param("now") Instant now,
                                   @Param("windowEnd") Instant windowEnd,
                                   Pageable pageable);
}