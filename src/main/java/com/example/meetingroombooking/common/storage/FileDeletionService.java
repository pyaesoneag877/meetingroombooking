package com.example.meetingroombooking.common.storage;

import com.example.meetingroombooking.common.job.JobLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileDeletionService {

    public static final int MAX_ATTEMPTS = 10;

    private final PendingFileDeletionRepository repository;
    private final ImageStorage imageStorage;
    private final JobLock jobLock;

    /**
     * Remembers a file that could not be deleted, so the retry job can try again. It runs in its own
     * transaction because it is called after the transaction that deleted the database row has ended.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void remember(String storageKey, String error) {
        if (repository.findByStorageKey(storageKey).isPresent()) {
            return;
        }
        PendingFileDeletion pending = new PendingFileDeletion();
        pending.setStorageKey(storageKey);
        pending.setLastError(truncate(error));
        repository.save(pending);
    }

    /** Tries to delete the remembered files once more; returns how many are gone now. */
    @Transactional
    public int retryPending(int batchSize) {
        if (!jobLock.tryLock(JobLock.FILE_RETRY)) {
            return 0;
        }
        List<PendingFileDeletion> due = repository.findByAttemptsLessThanOrderByCreatedAtAsc(
                MAX_ATTEMPTS, PageRequest.of(0, batchSize));

        int deleted = 0;
        for (PendingFileDeletion pending : due) {
            try {
                imageStorage.delete(pending.getStorageKey());
                repository.delete(pending);
                deleted++;
            } catch (RuntimeException ex) {
                pending.setAttempts(pending.getAttempts() + 1);
                pending.setLastError(truncate(ex.getMessage()));
                if (pending.getAttempts() >= MAX_ATTEMPTS) {
                    log.error("Giving up on deleting stored file {} after {} attempts: {}",
                            pending.getStorageKey(), MAX_ATTEMPTS, ex.getMessage());
                }
            }
        }
        return deleted;
    }

    private static String truncate(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= 500 ? text : text.substring(0, 500);
    }
}