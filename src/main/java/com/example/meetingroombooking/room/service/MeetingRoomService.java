package com.example.meetingroombooking.room.service;

import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.common.exception.BadRequestException;
import com.example.meetingroombooking.common.exception.ConflictException;
import com.example.meetingroombooking.common.exception.DuplicateResourceException;
import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import com.example.meetingroombooking.common.security.AuthenticatedUser;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.common.util.PageableUtils;
import com.example.meetingroombooking.organization.entity.Branch;
import com.example.meetingroombooking.organization.repository.BranchRepository;
import com.example.meetingroombooking.room.dto.RoomRequest;
import com.example.meetingroombooking.room.dto.RoomResponse;
import com.example.meetingroombooking.room.entity.MeetingRoom;
import com.example.meetingroombooking.room.repository.MeetingRoomRepository;
import com.example.meetingroombooking.room.repository.MeetingRoomSpecifications;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MeetingRoomService {

    private static final Set<String> SORTABLE_FIELDS = Set.of("roomName", "capacity", "createdAt", "status");

    private final MeetingRoomRepository roomRepository;
    private final BranchRepository branchRepository;

    @Transactional(readOnly = true)
    public Page<RoomResponse> list(UUID branchId, Status status, Integer minCapacity,
                                   String search, Pageable pageable) {
        PageableUtils.requireSortableBy(pageable, SORTABLE_FIELDS);
        AuthenticatedUser actor = SecurityUtils.currentUser();
        // non-admins only ever see active rooms, whatever filter they ask for
        Status effectiveStatus = actor.isAdmin() ? status : Status.ACTIVE;
        return roomRepository
                .findAll(MeetingRoomSpecifications.filter(
                        actor.organizationId(), branchId, effectiveStatus, minCapacity, search), pageable)
                .map(RoomResponse::from);
    }

    @Transactional(readOnly = true)
    public RoomResponse get(UUID id) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        return roomRepository.findByIdAndBranchOrganizationId(id, actor.organizationId())
                .filter(room -> actor.isAdmin() || room.getStatus() == Status.ACTIVE)
                .map(RoomResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting room", id));
    }

    @Transactional
    public RoomResponse create(RoomRequest request) {
        UUID organizationId = SecurityUtils.currentOrganizationId();
        Branch branch = requireActiveBranch(request.branchId(), organizationId);
        String name = request.roomName().trim();

        if (roomRepository.existsByBranchIdAndRoomNameIgnoreCase(branch.getId(), name)) {
            throw new DuplicateResourceException("Room '" + name + "' already exists in this branch");
        }

        MeetingRoom room = new MeetingRoom();
        room.setBranch(branch);
        applyDetails(room, name, request);
        return RoomResponse.from(roomRepository.save(room));
    }

    @Transactional
    public RoomResponse update(UUID id, RoomRequest request) {
        UUID organizationId = SecurityUtils.currentOrganizationId();
        MeetingRoom room = findInOrganization(id, organizationId);

        boolean sameBranch = room.getBranch().getId().equals(request.branchId());
        Branch targetBranch = sameBranch
                ? room.getBranch()
                : requireActiveBranch(request.branchId(), organizationId);
        String name = request.roomName().trim();

        if (roomRepository.existsByBranchIdAndRoomNameIgnoreCaseAndIdNot(targetBranch.getId(), name, id)) {
            throw new DuplicateResourceException("Room '" + name + "' already exists in this branch");
        }

        room.setBranch(targetBranch);
        applyDetails(room, name, request);
        return RoomResponse.from(room);
    }

    @Transactional
    public RoomResponse updateStatus(UUID id, Status newStatus) {
        MeetingRoom room = findInOrganization(id, SecurityUtils.currentOrganizationId());

        if (newStatus == Status.ACTIVE && room.getBranch().getStatus() != Status.ACTIVE) {
            throw new ConflictException("Activate the branch before activating its rooms");
        }
        // Day 17: reject INACTIVE while the room still has upcoming bookings
        room.setStatus(newStatus);
        return RoomResponse.from(room);
    }

    private void applyDetails(MeetingRoom room, String name, RoomRequest request) {
        room.setRoomName(name);
        room.setLocation(blankToNull(request.location()));
        room.setCapacity(request.capacity());
        room.setDescription(blankToNull(request.description()));
    }

    private MeetingRoom findInOrganization(UUID id, UUID organizationId) {
        return roomRepository.findByIdAndBranchOrganizationId(id, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting room", id));
    }

    private Branch requireActiveBranch(UUID branchId, UUID organizationId) {
        Branch branch = branchRepository.findByIdAndOrganizationId(branchId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch", branchId));
        if (branch.getStatus() != Status.ACTIVE) {
            throw new BadRequestException("Branch is inactive");
        }
        return branch;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}