package com.example.meetingroombooking.common.storage;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PendingFileDeletionRepository extends JpaRepository<PendingFileDeletion, UUID> {

    Optional<PendingFileDeletion> findByStorageKey(String storageKey);

    List<PendingFileDeletion> findByAttemptsLessThanOrderByCreatedAtAsc(int attempts, Pageable pageable);
}