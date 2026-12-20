package com.example.meetingroombooking.booking.repository;

import com.example.meetingroombooking.booking.entity.BookingParticipant;
import com.example.meetingroombooking.booking.entity.ResponseStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingParticipantRepository extends JpaRepository<BookingParticipant, UUID> {

    @Query("select p from BookingParticipant p left join fetch p.user "
            + "where p.booking.id = :bookingId order by p.createdAt asc, p.id asc")
    List<BookingParticipant> findByBookingWithUser(@Param("bookingId") UUID bookingId);

    long countByBookingId(UUID bookingId);

    Optional<BookingParticipant> findByIdAndBookingId(UUID id, UUID bookingId);

    Optional<BookingParticipant> findByBookingIdAndUserId(UUID bookingId, UUID userId);

    boolean existsByBookingIdAndUserId(UUID bookingId, UUID userId);

    boolean existsByBookingIdAndGuestEmailIgnoreCase(UUID bookingId, String guestEmail);

    /** Sets every answer of the booking back to "not responded" (used when the booking is moved). */
    @Modifying(flushAutomatically = true)
    @Query("update BookingParticipant p set p.responseStatus = :reset, p.updatedAt = :now "
            + "where p.booking.id = :bookingId and p.responseStatus <> :reset")
    int resetResponses(@Param("bookingId") UUID bookingId,
                       @Param("reset") ResponseStatus reset,
                       @Param("now") Instant now);

    @Query("select p.booking.id as bookingId, count(p) as total from BookingParticipant p "
            + "where p.booking.id in :bookingIds group by p.booking.id")
    List<ParticipantCountProjection> countByBookingIds(@Param("bookingIds") Collection<UUID> bookingIds);

    @Query("select p.booking.id as bookingId, p.responseStatus as answer from BookingParticipant p "
            + "where p.booking.id in :bookingIds and p.user.id = :userId")
    List<MyAnswerProjection> findAnswersOfUser(@Param("bookingIds") Collection<UUID> bookingIds,
                                               @Param("userId") UUID userId);

    Optional<BookingParticipant> findByBookingIdAndGuestEmailIgnoreCase(UUID bookingId, String guestEmail);
}