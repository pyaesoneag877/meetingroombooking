package com.example.meetingroombooking.room.repository;

import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.room.entity.MeetingRoom;
import com.example.meetingroombooking.room.entity.MeetingRoomEquipment;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.Collection;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class MeetingRoomSpecifications {

    private MeetingRoomSpecifications() {
    }

    public static Specification<MeetingRoom> filter(UUID organizationId, UUID branchId, Status status,
                                                    Integer minCapacity, String search,
                                                    Collection<String> equipmentIcons,
                                                    Collection<UUID> excludedRoomIds,
                                                    Collection<UUID> excludedBranchIds) {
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

            // the room must have an ACTIVE piece of equipment for every requested icon
            if (equipmentIcons != null) {
                for (String icon : equipmentIcons) {
                    Subquery<Integer> subquery = query.subquery(Integer.class);
                    Root<MeetingRoomEquipment> equipment = subquery.from(MeetingRoomEquipment.class);
                    subquery.select(cb.literal(1)).where(
                            cb.equal(equipment.get("meetingRoom").get("id"), root.get("id")),
                            cb.equal(equipment.get("icon"), icon),
                            cb.equal(equipment.get("status"), Status.ACTIVE));
                    predicates.add(cb.exists(subquery));
                }
            }

            if (excludedRoomIds != null && !excludedRoomIds.isEmpty()) {
                predicates.add(cb.not(root.get("id").in(excludedRoomIds)));
            }
            if (excludedBranchIds != null && !excludedBranchIds.isEmpty()) {
                predicates.add(cb.not(root.get("branch").get("id").in(excludedBranchIds)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}