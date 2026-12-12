package com.example.meetingroombooking.room.repository;

import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.room.entity.MeetingRoomEquipment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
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

    @Query("select e.meetingRoom.id as roomId, e.icon as icon from MeetingRoomEquipment e "
            + "where e.meetingRoom.id in :roomIds and e.status = :status order by e.icon")
    List<RoomIconProjection> findIconsByRoomIds(@Param("roomIds") Collection<UUID> roomIds,
                                                @Param("status") Status status);
}