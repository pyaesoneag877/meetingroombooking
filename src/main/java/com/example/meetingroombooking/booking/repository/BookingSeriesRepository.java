package com.example.meetingroombooking.booking.repository;

import com.example.meetingroombooking.booking.entity.BookingSeries;
import org.springframework.data.jpa.repository.JpaRepository;
import com.example.meetingroombooking.booking.entity.BookingStatus;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface BookingSeriesRepository extends JpaRepository<BookingSeries, UUID> {

    Optional<BookingSeries> findByIdAndMeetingRoomBranchOrganizationId(UUID id, UUID organizationId);

    /** Series that have no open occurrence left, and at least one that actually took place. */
    @Modifying(flushAutomatically = true)
    @Query("update BookingSeries s set s.bookingStatus = :target, s.updatedAt = :now "
            + "where s.bookingStatus in :open "
            + "and not exists (select 1 from Booking b where b.bookingSeries = s and b.bookingStatus in :open) "
            + "and exists (select 1 from Booking b where b.bookingSeries = s and b.bookingStatus in :happened)")
    int markFinished(@Param("target") BookingStatus target,
                     @Param("open") Collection<BookingStatus> open,
                     @Param("happened") Collection<BookingStatus> happened,
                     @Param("now") Instant now);

    /** Series that have no open occurrence left and none that took place: every occurrence was cancelled. */
    @Modifying(flushAutomatically = true)
    @Query("update BookingSeries s set s.bookingStatus = :target, s.updatedAt = :now "
            + "where s.bookingStatus in :open "
            + "and not exists (select 1 from Booking b where b.bookingSeries = s and b.bookingStatus in :open) "
            + "and not exists (select 1 from Booking b where b.bookingSeries = s and b.bookingStatus in :happened)")
    int markAbandoned(@Param("target") BookingStatus target,
                      @Param("open") Collection<BookingStatus> open,
                      @Param("happened") Collection<BookingStatus> happened,
                      @Param("now") Instant now);
}