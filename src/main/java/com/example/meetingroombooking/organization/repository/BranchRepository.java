package com.example.meetingroombooking.organization.repository;

import com.example.meetingroombooking.organization.entity.Branch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BranchRepository extends JpaRepository<Branch, UUID> {

    List<Branch> findByOrganizationId(UUID organizationId);

    Optional<Branch> findByIdAndOrganizationId(UUID id, UUID organizationId);

    boolean existsByOrganizationIdAndBranchNameIgnoreCase(UUID organizationId, String branchName);
}