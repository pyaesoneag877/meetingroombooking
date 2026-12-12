package com.example.meetingroombooking.room.repository;

import com.example.meetingroombooking.room.entity.MeetingRoomImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MeetingRoomImageRepository extends JpaRepository<MeetingRoomImage, UUID> {

    long countByMeetingRoomId(UUID meetingRoomId);

    Optional<MeetingRoomImage> findByIdAndMeetingRoomId(UUID id, UUID meetingRoomId);

    Optional<MeetingRoomImage> findFirstByMeetingRoomIdOrderBySortOrderAscCreatedAtAsc(UUID meetingRoomId);

    @Query("select i from MeetingRoomImage i where i.meetingRoom.id = :roomId "
            + "order by i.sortOrder asc, i.createdAt asc")
    List<MeetingRoomImage> findByRoomOrdered(@Param("roomId") UUID roomId);

    @Query("select coalesce(max(i.sortOrder), -1) from MeetingRoomImage i where i.meetingRoom.id = :roomId")
    int findMaxSortOrder(@Param("roomId") UUID roomId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update MeetingRoomImage i set i.primaryImage = false "
            + "where i.meetingRoom.id = :roomId and i.primaryImage = true")
    int clearPrimary(@Param("roomId") UUID roomId);

    @Query("select i.meetingRoom.id as roomId, i.imageUrl as url from MeetingRoomImage i "
            + "where i.meetingRoom.id in :roomIds and i.primaryImage = true")
    List<RoomImageProjection> findPrimaryImages(@Param("roomIds") Collection<UUID> roomIds);
}