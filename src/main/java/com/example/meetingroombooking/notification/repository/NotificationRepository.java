package com.example.meetingroombooking.notification.repository;

import com.example.meetingroombooking.notification.entity.Channel;
import com.example.meetingroombooking.notification.entity.Notification;
import com.example.meetingroombooking.notification.entity.NotificationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.QueryHints;

import java.util.List;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    Page<Notification> findByUserIdAndChannel(UUID userId, Channel channel, Pageable pageable);

    Page<Notification> findByUserIdAndChannelAndReadAtIsNull(UUID userId, Channel channel, Pageable pageable);

    long countByUserIdAndChannelAndReadAtIsNull(UUID userId, Channel channel);

    Optional<Notification> findByIdAndUserId(UUID id, UUID userId);

    @Modifying(flushAutomatically = true)
    @Query("update Notification n set n.readAt = :now, n.updatedAt = :now, n.notificationStatus = :status "
            + "where n.user.id = :userId and n.channel = :channel and n.readAt is null")
    int markAllRead(@Param("userId") UUID userId,
                    @Param("channel") Channel channel,
                    @Param("now") Instant now,
                    @Param("status") NotificationStatus status);

    @Modifying
    @Query("delete from Notification n where n.readAt < :cutoff")
    int deleteReadBefore(@Param("cutoff") Instant cutoff);

    /** The next emails that are due, locked for this transaction; rows another server holds are skipped. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("select n from Notification n where n.channel = :channel and n.attempts < :maxAttempts "
            + "and (n.notificationStatus = :pending "
            + "or (n.notificationStatus = :failed and n.updatedAt <= :retryBefore)) "
            + "order by n.createdAt asc, n.id asc")
    List<Notification> lockDueEmails(@Param("channel") Channel channel,
                                     @Param("maxAttempts") int maxAttempts,
                                     @Param("pending") NotificationStatus pending,
                                     @Param("failed") NotificationStatus failed,
                                     @Param("retryBefore") Instant retryBefore,
                                     Pageable pageable);

    @Modifying
    @Query("delete from Notification n where n.channel = :channel and n.notificationStatus = :status "
            + "and n.updatedAt < :cutoff")
    int deleteStale(@Param("channel") Channel channel,
                    @Param("status") NotificationStatus status,
                    @Param("cutoff") Instant cutoff);
}