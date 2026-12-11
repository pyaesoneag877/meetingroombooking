package com.example.meetingroombooking.organization.repository;

import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.organization.entity.Branch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BranchRepository extends JpaRepository<Branch, UUID>, JpaSpecificationExecutor<Branch> {

    List<Branch> findByOrganizationId(UUID organizationId);

    Optional<Branch> findByIdAndOrganizationId(UUID id, UUID organizationId);

    boolean existsByOrganizationIdAndBranchNameIgnoreCase(UUID organizationId, String branchName);

    boolean existsByOrganizationIdAndBranchNameIgnoreCaseAndIdNot(UUID organizationId, String branchName, UUID id);

    long countByOrganizationIdAndStatus(UUID organizationId, Status status);
}