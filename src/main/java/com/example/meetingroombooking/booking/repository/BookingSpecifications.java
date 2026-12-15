package com.example.meetingroombooking.booking.repository;

import com.example.meetingroombooking.booking.dto.BookingTiming;
import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.booking.entity.BookingParticipant;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class BookingSpecifications {

    private BookingSpecifications() {
    }

    public static Specification<Booking> filter(BookingFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(
                    root.get("meetingRoom").get("branch").get("organization").get("id"), filter.organizationId()));

            if (filter.organizerId() != null) {
                predicates.add(cb.equal(root.get("user").get("id"), filter.organizerId()));
            }
            if (filter.invitedUserId() != null) {
                Subquery<Integer> invited = query.subquery(Integer.class);
                Root<BookingParticipant> participant = invited.from(BookingParticipant.class);
                invited.select(cb.literal(1)).where(
                        cb.equal(participant.get("booking").get("id"), root.get("id")),
                        cb.equal(participant.get("user").get("id"), filter.invitedUserId()));
                predicates.add(cb.exists(invited));
            }
            if (filter.statuses() != null && !filter.statuses().isEmpty()) {
                predicates.add(root.get("bookingStatus").in(filter.statuses()));
            }
            if (filter.roomId() != null) {
                predicates.add(cb.equal(root.get("meetingRoom").get("id"), filter.roomId()));
            }
            if (filter.branchId() != null) {
                predicates.add(cb.equal(root.get("meetingRoom").get("branch").get("id"), filter.branchId()));
            }
            if (filter.startFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get("startTime"), filter.startFrom()));
            }
            if (filter.startBefore() != null) {
                predicates.add(cb.lessThan(root.<Instant>get("startTime"), filter.startBefore()));
            }
            if (filter.timing() == BookingTiming.UPCOMING) {
                predicates.add(cb.greaterThan(root.<Instant>get("endTime"), filter.now()));
            } else if (filter.timing() == BookingTiming.PAST) {
                predicates.add(cb.lessThanOrEqualTo(root.<Instant>get("endTime"), filter.now()));
            }
            if (filter.search() != null && !filter.search().isBlank()) {
                String pattern = "%" + filter.search().trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("meetingRoom").get("roomName")), pattern)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}