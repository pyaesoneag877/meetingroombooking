package com.example.meetingroombooking.room.repository;

import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.room.entity.MeetingRoom;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;
import java.util.UUID;

public interface MeetingRoomRepository
        extends JpaRepository<MeetingRoom, UUID>, JpaSpecificationExecutor<MeetingRoom> {

    Optional<MeetingRoom> findByIdAndBranchOrganizationId(UUID id, UUID organizationId);

    boolean existsByBranchIdAndRoomNameIgnoreCase(UUID branchId, String roomName);

    boolean existsByBranchIdAndRoomNameIgnoreCaseAndIdNot(UUID branchId, String roomName, UUID id);

    boolean existsByBranchIdAndStatus(UUID branchId, Status status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<MeetingRoom> findWithLockById(UUID id);
}