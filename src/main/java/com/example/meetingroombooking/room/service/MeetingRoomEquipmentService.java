package com.example.meetingroombooking.room.service;

import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.repository.BookingEquipmentRepository;
import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.common.exception.ConflictException;
import com.example.meetingroombooking.common.exception.DuplicateResourceException;
import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import com.example.meetingroombooking.common.security.AuthenticatedUser;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.room.dto.EquipmentRequest;
import com.example.meetingroombooking.room.dto.EquipmentResponse;
import com.example.meetingroombooking.room.entity.MeetingRoom;
import com.example.meetingroombooking.room.entity.MeetingRoomEquipment;
import com.example.meetingroombooking.room.repository.MeetingRoomEquipmentRepository;
import com.example.meetingroombooking.room.repository.MeetingRoomRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MeetingRoomEquipmentService {

    private final MeetingRoomEquipmentRepository equipmentRepository;
    private final MeetingRoomRepository roomRepository;
    private final BookingEquipmentRepository bookingEquipmentRepository;

    @Transactional(readOnly = true)
    public List<EquipmentResponse> list(UUID roomId, Status status) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        MeetingRoom room = findVisibleRoom(roomId, actor);

        // non-admins only ever see active equipment, whatever filter they ask for
        Status effectiveStatus = actor.isAdmin() ? status : Status.ACTIVE;
        List<MeetingRoomEquipment> items = effectiveStatus == null
                ? equipmentRepository.findByMeetingRoomIdOrderByEquipmentNameAsc(room.getId())
                : equipmentRepository.findByMeetingRoomIdAndStatusOrderByEquipmentNameAsc(
                room.getId(), effectiveStatus);
        return items.stream().map(EquipmentResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public EquipmentResponse get(UUID roomId, UUID id) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        return EquipmentResponse.from(findEquipment(roomId, id, actor));
    }

    @Transactional
    public EquipmentResponse create(UUID roomId, EquipmentRequest request) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        MeetingRoom room = findVisibleRoom(roomId, actor);
        String name = request.equipmentName().trim();

        if (equipmentRepository.existsByMeetingRoomIdAndEquipmentNameIgnoreCase(room.getId(), name)) {
            throw new DuplicateResourceException("Equipment '" + name + "' already exists in this room");
        }

        MeetingRoomEquipment equipment = new MeetingRoomEquipment();
        equipment.setMeetingRoom(room);
        equipment.setEquipmentName(name);
        equipment.setQuantity(request.quantity());
        if (request.icon() != null) {
            equipment.setIcon(request.icon());
        }
        return EquipmentResponse.from(equipmentRepository.save(equipment));
    }

    @Transactional
    public EquipmentResponse update(UUID roomId, UUID id, EquipmentRequest request) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        MeetingRoomEquipment equipment = findEquipment(roomId, id, actor);
        String name = request.equipmentName().trim();

        if (equipmentRepository.existsByMeetingRoomIdAndEquipmentNameIgnoreCaseAndIdNot(
                equipment.getMeetingRoom().getId(), name, id)) {
            throw new DuplicateResourceException("Equipment '" + name + "' already exists in this room");
        }

        int reserved = bookingEquipmentRepository.maxReservedQuantity(id, BookingStatus.OCCUPYING, Instant.now());
        if (request.quantity() < reserved) {
            throw new ConflictException("Upcoming bookings reserve up to " + reserved + " of this equipment");
        }

        equipment.setEquipmentName(name);
        equipment.setQuantity(request.quantity());
        if (request.icon() != null) {
            equipment.setIcon(request.icon());
        }
        return EquipmentResponse.from(equipment);
    }

    @Transactional
    public EquipmentResponse updateStatus(UUID roomId, UUID id, Status newStatus) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        MeetingRoomEquipment equipment = findEquipment(roomId, id, actor);

        if (newStatus == Status.INACTIVE
                && bookingEquipmentRepository.existsReserved(id, BookingStatus.OCCUPYING, Instant.now())) {
            throw new ConflictException("Upcoming bookings still reserve this equipment");
        }

        equipment.setStatus(newStatus);
        return EquipmentResponse.from(equipment);
    }

    // Step 1 of the tenant scoping: the room must belong to the caller's organization.
    private MeetingRoom findVisibleRoom(UUID roomId, AuthenticatedUser actor) {
        return roomRepository.findByIdAndBranchOrganizationId(roomId, actor.organizationId())
                .filter(room -> actor.isAdmin() || room.getStatus() == Status.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting room", roomId));
    }

    // Step 2: the equipment must belong to that room.
    private MeetingRoomEquipment findEquipment(UUID roomId, UUID id, AuthenticatedUser actor) {
        MeetingRoom room = findVisibleRoom(roomId, actor);
        return equipmentRepository.findByIdAndMeetingRoomId(id, room.getId())
                .filter(equipment -> actor.isAdmin() || equipment.getStatus() == Status.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Equipment", id));
    }
}