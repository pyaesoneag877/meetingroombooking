package com.example.meetingroombooking.organization.service;

import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.common.exception.ConflictException;
import com.example.meetingroombooking.common.exception.DuplicateResourceException;
import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import com.example.meetingroombooking.common.security.AuthenticatedUser;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.common.util.PageableUtils;
import com.example.meetingroombooking.organization.dto.BranchRequest;
import com.example.meetingroombooking.organization.dto.BranchResponse;
import com.example.meetingroombooking.organization.dto.CreateBranchRequest;
import com.example.meetingroombooking.organization.entity.Branch;
import com.example.meetingroombooking.organization.repository.BranchRepository;
import com.example.meetingroombooking.organization.repository.BranchSpecifications;
import com.example.meetingroombooking.organization.repository.OrganizationRepository;
import com.example.meetingroombooking.room.repository.MeetingRoomRepository;
import com.example.meetingroombooking.user.entity.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BranchService {

    private static final Set<String> SORTABLE_FIELDS = Set.of("branchName", "createdAt", "status");

    private final BranchRepository branchRepository;
    private final OrganizationRepository organizationRepository;
    private final MeetingRoomRepository meetingRoomRepository;
    private final BranchWorkingHoursService workingHoursService;

    @Transactional(readOnly = true)
    public Page<BranchResponse> list(Status status, String search, Pageable pageable) {
        PageableUtils.requireSortableBy(pageable, SORTABLE_FIELDS);
        AuthenticatedUser actor = SecurityUtils.currentUser();
        // non-admins only ever see active branches, whatever filter they ask for
        Status effectiveStatus = isAdmin(actor) ? status : Status.ACTIVE;
        return branchRepository
                .findAll(BranchSpecifications.filter(actor.organizationId(), effectiveStatus, search), pageable)
                .map(BranchResponse::from);
    }

    @Transactional(readOnly = true)
    public BranchResponse get(UUID id) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        return branchRepository.findByIdAndOrganizationId(id, actor.organizationId())
                .filter(branch -> isAdmin(actor) || branch.getStatus() == Status.ACTIVE)
                .map(BranchResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Branch", id));
    }

    @Transactional
    public BranchResponse create(CreateBranchRequest request) {
        UUID organizationId = SecurityUtils.currentOrganizationId();
        String name = request.branchName().trim();
        if (branchRepository.existsByOrganizationIdAndBranchNameIgnoreCase(organizationId, name)) {
            throw new DuplicateResourceException("Branch '" + name + "' already exists");
        }

        Branch branch = new Branch();
        branch.setOrganization(organizationRepository.getReferenceById(organizationId));
        branch.setBranchName(name);
        Branch saved = branchRepository.save(branch);

        // every branch always has working hours; invalid hours roll the whole creation back
        workingHoursService.initialize(saved,
                request.workingHours() != null ? request.workingHours().days() : null);
        return BranchResponse.from(saved);
    }

    @Transactional
    public BranchResponse update(UUID id, BranchRequest request) {
        UUID organizationId = SecurityUtils.currentOrganizationId();
        Branch branch = findInOrganization(id, organizationId);

        String name = request.branchName().trim();
        if (branchRepository.existsByOrganizationIdAndBranchNameIgnoreCaseAndIdNot(organizationId, name, id)) {
            throw new DuplicateResourceException("Branch '" + name + "' already exists");
        }
        branch.setBranchName(name);
        return BranchResponse.from(branch);
    }

    @Transactional
    public BranchResponse updateStatus(UUID id, Status newStatus) {
        UUID organizationId = SecurityUtils.currentOrganizationId();
        Branch branch = findInOrganization(id, organizationId);

        if (newStatus == Status.INACTIVE && branch.getStatus() == Status.ACTIVE
                && branchRepository.countByOrganizationIdAndStatus(organizationId, Status.ACTIVE) <= 1) {
            throw new ConflictException("The last active branch cannot be deactivated");
        }
        if (newStatus == Status.INACTIVE && branch.getStatus() == Status.ACTIVE
                && meetingRoomRepository.existsByBranchIdAndStatus(id, Status.ACTIVE)) {
            throw new ConflictException("Deactivate or move the active rooms of this branch first");
        }
        branch.setStatus(newStatus);
        return BranchResponse.from(branch);
    }

    private Branch findInOrganization(UUID id, UUID organizationId) {
        return branchRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch", id));
    }

    private boolean isAdmin(AuthenticatedUser actor) {
        return actor.role() == Role.OWNER || actor.role() == Role.ADMIN;
    }
}