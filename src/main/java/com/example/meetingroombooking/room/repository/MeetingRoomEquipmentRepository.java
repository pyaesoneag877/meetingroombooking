package com.example.meetingroombooking.room.repository;

import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.room.entity.MeetingRoomEquipment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MeetingRoomEquipmentRepository extends JpaRepository<MeetingRoomEquipment, UUID> {

    Optional<MeetingRoomEquipment> findByIdAndMeetingRoomId(UUID id, UUID meetingRoomId);

    List<MeetingRoomEquipment> findByMeetingRoomIdOrderByEquipmentNameAsc(UUID meetingRoomId);

    List<MeetingRoomEquipment> findByMeetingRoomIdAndStatusOrderByEquipmentNameAsc(UUID meetingRoomId, Status status);

    boolean existsByMeetingRoomIdAndEquipmentNameIgnoreCase(UUID meetingRoomId, String equipmentName);

    boolean existsByMeetingRoomIdAndEquipmentNameIgnoreCaseAndIdNot(UUID meetingRoomId, String equipmentName,
                                                                    UUID id);
}