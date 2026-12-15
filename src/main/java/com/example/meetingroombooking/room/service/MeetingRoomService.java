package com.example.meetingroombooking.room.service;

import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.repository.BookingRepository;
import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.common.exception.BadRequestException;
import com.example.meetingroombooking.common.exception.ConflictException;
import com.example.meetingroombooking.common.exception.DuplicateResourceException;
import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import com.example.meetingroombooking.common.security.AuthenticatedUser;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.common.storage.ImageStorage;
import com.example.meetingroombooking.common.util.PageableUtils;
import com.example.meetingroombooking.organization.entity.Branch;
import com.example.meetingroombooking.organization.repository.BranchRepository;
import com.example.meetingroombooking.organization.service.WorkingHoursPolicy;
import com.example.meetingroombooking.room.dto.RoomRequest;
import com.example.meetingroombooking.room.dto.RoomResponse;
import com.example.meetingroombooking.room.dto.RoomSummaryResponse;
import com.example.meetingroombooking.room.entity.MeetingRoom;
import com.example.meetingroombooking.room.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class MeetingRoomService {

    private static final Set<String> SORTABLE_FIELDS = Set.of("roomName", "capacity", "createdAt", "status");

    private final MeetingRoomRepository roomRepository;
    private final BranchRepository branchRepository;
    private final MeetingRoomEquipmentRepository equipmentRepository;
    private final MeetingRoomImageRepository imageRepository;
    private final RoomAvailabilityQuery availabilityQuery;
    private final ImageStorage imageStorage;
    private final WorkingHoursPolicy workingHoursPolicy;
    private final BookingRepository bookingRepository;

    @Transactional(readOnly = true)
    public Page<RoomSummaryResponse> list(UUID branchId, Status status, Integer minCapacity, String search,
                                          List<String> equipment, Instant availableFrom, Instant availableTo,
                                          Pageable pageable) {
        PageableUtils.requireSortableBy(pageable, SORTABLE_FIELDS);
        validateAvailabilityWindow(availableFrom, availableTo);
        List<String> icons = normalizeIcons(equipment);

        AuthenticatedUser actor = SecurityUtils.currentUser();
        // non-admins only ever see active rooms, whatever filter they ask for
        Status effectiveStatus = actor.isAdmin() ? status : Status.ACTIVE;

        Set<UUID> busyRoomIds = availableFrom == null
                ? Set.of()
                : availabilityQuery.findBusyRoomIds(actor.organizationId(), availableFrom, availableTo);

        Set<UUID> closedBranchIds = availableFrom == null
                ? Set.of()
                : workingHoursPolicy.findClosedBranchIds(actor.organizationId(), availableFrom, availableTo);

        Page<MeetingRoom> page = roomRepository.findAll(
                MeetingRoomSpecifications.filter(actor.organizationId(), branchId, effectiveStatus,
                        minCapacity, search, icons, busyRoomIds, closedBranchIds),
                pageable);
        return new PageImpl<>(toSummaries(page.getContent()), pageable, page.getTotalElements());
    }

    private List<RoomSummaryResponse> toSummaries(List<MeetingRoom> rooms) {
        if (rooms.isEmpty()) {
            return List.of();
        }
        List<UUID> roomIds = rooms.stream().map(MeetingRoom::getId).toList();

        Map<UUID, List<String>> iconsByRoom = new HashMap<>();
        for (RoomIconProjection row : equipmentRepository.findIconsByRoomIds(roomIds, Status.ACTIVE)) {
            List<String> icons = iconsByRoom.computeIfAbsent(row.getRoomId(), key -> new ArrayList<>());
            if (!icons.contains(row.getIcon())) {
                icons.add(row.getIcon());
            }
        }

        Map<UUID, String> imageByRoom = new HashMap<>();
        for (RoomImageProjection row : imageRepository.findPrimaryImages(roomIds)) {
            imageByRoom.put(row.getRoomId(), imageStorage.thumbnailUrl(row.getUrl(), 400));
        }

        return rooms.stream()
                .map(room -> RoomSummaryResponse.from(
                        room,
                        imageByRoom.get(room.getId()),
                        iconsByRoom.getOrDefault(room.getId(), List.of())))
                .toList();
    }

    private void validateAvailabilityWindow(Instant from, Instant to) {
        if ((from == null) != (to == null)) {
            throw new BadRequestException("availableFrom and availableTo must be provided together");
        }
        if (from != null && !to.isAfter(from)) {
            throw new BadRequestException("availableTo must be after availableFrom");
        }
    }

    private List<String> normalizeIcons(List<String> equipment) {
        if (equipment == null) {
            return List.of();
        }
        List<String> icons = equipment.stream()
                .filter(Objects::nonNull)
                .map(value -> value.trim().toLowerCase(Locale.ROOT))
                .filter(value -> !value.isEmpty())
                .distinct()
                .toList();
        if (icons.size() > 10) {
            throw new BadRequestException("At most 10 equipment filters are allowed");
        }
        return icons;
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
        if (newStatus == Status.INACTIVE && room.getStatus() == Status.ACTIVE
                && bookingRepository.existsUpcoming(room.getId(), BookingStatus.OCCUPYING, Instant.now())) {
            throw new ConflictException("The room still has upcoming bookings; cancel or move them first");
        }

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