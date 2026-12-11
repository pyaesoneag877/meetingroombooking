package com.example.meetingroombooking.organization.repository;

import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.organization.entity.Branch;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class BranchSpecifications {

    private BranchSpecifications() {
    }

    public static Specification<Branch> filter(UUID organizationId, Status status, String search) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("organization").get("id"), organizationId));

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.like(cb.lower(root.get("branchName")), pattern));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}