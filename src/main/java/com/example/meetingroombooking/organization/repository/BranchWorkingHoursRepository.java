package com.example.meetingroombooking.organization.repository;

import com.example.meetingroombooking.organization.entity.BranchWorkingHours;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BranchWorkingHoursRepository extends JpaRepository<BranchWorkingHours, UUID> {

    List<BranchWorkingHours> findByBranchId(UUID branchId);

    List<BranchWorkingHours> findByOrganizationId(UUID organizationId);

    void deleteByBranchId(UUID branchId);
}