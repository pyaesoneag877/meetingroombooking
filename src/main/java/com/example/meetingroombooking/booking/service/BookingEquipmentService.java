package com.example.meetingroombooking.booking.service;

import com.example.meetingroombooking.booking.dto.BookingEquipmentResponse;
import com.example.meetingroombooking.booking.dto.EquipmentSelection;
import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.booking.entity.BookingEquipment;
import com.example.meetingroombooking.booking.repository.BookingEquipmentRepository;
import com.example.meetingroombooking.booking.repository.BookingParticipantRepository;
import com.example.meetingroombooking.booking.repository.BookingRepository;
import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.common.exception.BadRequestException;
import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import com.example.meetingroombooking.common.security.AuthenticatedUser;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.room.entity.MeetingRoom;
import com.example.meetingroombooking.room.entity.MeetingRoomEquipment;
import com.example.meetingroombooking.room.repository.MeetingRoomEquipmentRepository;
import com.example.meetingroombooking.user.entity.User;
import com.example.meetingroombooking.user.service.ActorService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BookingEquipmentService {

    private final BookingEquipmentRepository bookingEquipmentRepository;
    private final MeetingRoomEquipmentRepository equipmentRepository;
    private final BookingRepository bookingRepository;
    private final BookingParticipantRepository participantRepository;
    private final ActorService actorService;
    private final BookingChangePolicy changePolicy;
    private final EntityManager entityManager;

    @Transactional(readOnly = true)
    public List<BookingEquipmentResponse> list(UUID bookingId) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        Booking booking = findBooking(bookingId);
        boolean visible = actor.isAdmin()
                || booking.getUser().getId().equals(actor.userId())
                || participantRepository.existsByBookingIdAndUserId(booking.getId(), actor.userId());
        if (!visible) {
            throw new ResourceNotFoundException("Booking", bookingId);
        }
        return bookingEquipmentRepository.findByBookingId(booking.getId()).stream()
                .map(BookingEquipmentResponse::from)
                .toList();
    }

    @Transactional
    public List<BookingEquipmentResponse> replace(UUID bookingId, List<EquipmentSelection> selections) {
        User actor = actorService.requireActiveUser();
        Booking booking = findBooking(bookingId);
        if (!actor.getRole().isAdmin() && !booking.getUser().getId().equals(actor.getId())) {
            throw new ResourceNotFoundException("Booking", bookingId);
        }
        // lock the booking so two concurrent replacements cannot trip over each other
        entityManager.refresh(booking, LockModeType.PESSIMISTIC_WRITE);
        changePolicy.requireOpen(booking, "Equipment");
        return apply(booking, booking.getMeetingRoom(), selections);
    }

    /**
     * Replaces the booking's equipment with the given selection for {@code room}. Everything is validated
     * before anything is changed. Used when a booking is created, edited or moved.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<BookingEquipmentResponse> apply(Booking booking, MeetingRoom room, List<EquipmentSelection> selections) {
        List<EquipmentSelection> wanted = selections == null ? List.of() : selections;

        Set<UUID> ids = new HashSet<>();
        for (EquipmentSelection selection : wanted) {
            if (!ids.add(selection.equipmentId())) {
                throw new BadRequestException("equipment contains duplicates");
            }
        }
        Map<UUID, MeetingRoomEquipment> byId = new HashMap<>();
        equipmentRepository.findAllById(ids).forEach(item -> byId.put(item.getId(), item));

        List<BookingEquipment> rows = new ArrayList<>();
        for (EquipmentSelection selection : wanted) {
            MeetingRoomEquipment item = byId.get(selection.equipmentId());
            // an item of another room or organization is reported as "not found" like any unknown id
            if (item == null
                    || !item.getMeetingRoom().getId().equals(room.getId())
                    || item.getStatus() != Status.ACTIVE) {
                throw new ResourceNotFoundException("Equipment", selection.equipmentId());
            }
            if (selection.quantity() > item.getQuantity()) {
                throw new BadRequestException(
                        item.getEquipmentName() + ": only " + item.getQuantity() + " available in this room");
            }
            BookingEquipment row = new BookingEquipment();
            row.setBooking(booking);
            row.setEquipment(item);
            row.setQuantity(selection.quantity());
            rows.add(row);
        }

        bookingEquipmentRepository.deleteByBookingId(booking.getId());
        bookingEquipmentRepository.saveAllAndFlush(rows);
        return rows.stream()
                .map(BookingEquipmentResponse::from)
                .sorted(Comparator.comparing(BookingEquipmentResponse::equipmentName))
                .toList();
    }

    /** Drops the whole selection; returns how many items were removed. */
    @Transactional(propagation = Propagation.MANDATORY)
    public int removeAll(Booking booking) {
        return bookingEquipmentRepository.deleteByBookingId(booking.getId());
    }

    private Booking findBooking(UUID bookingId) {
        return bookingRepository
                .findByIdAndMeetingRoomBranchOrganizationId(bookingId, SecurityUtils.currentOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking", bookingId));
    }
}