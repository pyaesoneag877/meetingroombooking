package com.example.meetingroombooking.booking.repository;

import com.example.meetingroombooking.booking.entity.BookingEquipment;
import com.example.meetingroombooking.booking.entity.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface BookingEquipmentRepository extends JpaRepository<BookingEquipment, UUID> {

    @Query("select be from BookingEquipment be join fetch be.equipment e "
            + "where be.booking.id = :bookingId order by e.equipmentName asc")
    List<BookingEquipment> findByBookingId(@Param("bookingId") UUID bookingId);

    @Modifying(flushAutomatically = true)
    @Query("delete from BookingEquipment be where be.booking.id = :bookingId")
    int deleteByBookingId(@Param("bookingId") UUID bookingId);

    /** The largest quantity of this item that a still-upcoming booking holds (bookings of a room never overlap). */
    @Query("select coalesce(max(be.quantity), 0) from BookingEquipment be "
            + "where be.equipment.id = :equipmentId and be.booking.bookingStatus in :statuses "
            + "and be.booking.endTime > :now")
    int maxReservedQuantity(@Param("equipmentId") UUID equipmentId,
                            @Param("statuses") Collection<BookingStatus> statuses,
                            @Param("now") Instant now);

    @Query("select count(be) > 0 from BookingEquipment be "
            + "where be.equipment.id = :equipmentId and be.booking.bookingStatus in :statuses "
            + "and be.booking.endTime > :now")
    boolean existsReserved(@Param("equipmentId") UUID equipmentId,
                           @Param("statuses") Collection<BookingStatus> statuses,
                           @Param("now") Instant now);

    @Query("select be from BookingEquipment be join fetch be.equipment e "
            + "where be.booking.id in :bookingIds order by e.equipmentName asc")
    List<BookingEquipment> findByBookingIds(@Param("bookingIds") Collection<UUID> bookingIds);
}