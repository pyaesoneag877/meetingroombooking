package com.example.meetingroombooking.common.job;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Makes sure only one server instance runs a given job at a time. The lock belongs to the current
 * transaction and is released automatically when it ends; nobody ever waits for it.
 */
@Component
@RequiredArgsConstructor
public class JobLock {

    public static final long COMPLETE_BOOKINGS = 910_001L;
    public static final long EXPIRE_BOOKINGS = 910_002L;
    public static final long SERIES_STATUS = 910_003L;
    public static final long TOKEN_CLEANUP = 910_004L;
    public static final long FILE_RETRY = 910_005L;
    public static final long NOTIFICATION_CLEANUP = 910_006L;

    private final EntityManager entityManager;

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean tryLock(long key) {
        Object result = entityManager.createNativeQuery("select pg_try_advisory_xact_lock(:key)")
                .setParameter("key", key)
                .getSingleResult();
        return Boolean.TRUE.equals(result);
    }
}