package com.example.meetingroombooking.room.repository;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class RoomAvailabilityQuery {

    private final EntityManager entityManager;

    /**
     * Rooms of the organization that already have an active (PENDING or CONFIRMED) booking
     * overlapping [rangeStart, rangeEnd). Back-to-back bookings do not overlap.
     */
    @SuppressWarnings("unchecked")
    public Set<UUID> findBusyRoomIds(UUID organizationId, Instant rangeStart, Instant rangeEnd) {
        List<UUID> ids = entityManager.createNativeQuery("""
                        select distinct b.meeting_room_id
                        from booking b
                        join meeting_room r on r.id = b.meeting_room_id
                        join branch br on br.id = r.branch_id
                        where br.organization_id = :organizationId
                          and b.booking_status in ('PENDING', 'CONFIRMED')
                          and b.start_time < :rangeEnd
                          and b.end_time > :rangeStart
                        """, UUID.class)
                .setParameter("organizationId", organizationId)
                .setParameter("rangeStart", rangeStart)
                .setParameter("rangeEnd", rangeEnd)
                .getResultList();
        return new HashSet<>(ids);
    }
}