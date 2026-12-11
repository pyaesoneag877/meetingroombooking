package com.example.meetingroombooking.room.repository;

import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.room.entity.MeetingRoom;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class MeetingRoomSpecifications {

    private MeetingRoomSpecifications() {
    }

    public static Specification<MeetingRoom> filter(UUID organizationId, UUID branchId, Status status,
                                                    Integer minCapacity, String search) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("branch").get("organization").get("id"), organizationId));

            if (branchId != null) {
                predicates.add(cb.equal(root.get("branch").get("id"), branchId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (minCapacity != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<Integer>get("capacity"), minCapacity));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("roomName")), pattern),
                        cb.like(cb.lower(root.get("location")), pattern)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}