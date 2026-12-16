package com.example.meetingroombooking.notification.service;

import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.common.util.PageableUtils;
import com.example.meetingroombooking.notification.dto.NotificationResponse;
import com.example.meetingroombooking.notification.entity.Channel;
import com.example.meetingroombooking.notification.entity.Notification;
import com.example.meetingroombooking.notification.entity.NotificationStatus;
import com.example.meetingroombooking.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** A user only ever sees and changes their own notifications. */
@Service
@RequiredArgsConstructor
public class NotificationQueryService {

    private static final Set<String> SORTABLE_FIELDS = Set.of("createdAt");

    private final NotificationRepository repository;

    @Transactional(readOnly = true)
    public Page<NotificationResponse> list(boolean unreadOnly, Pageable pageable) {
        PageableUtils.requireSortableBy(pageable, SORTABLE_FIELDS);
        UUID userId = SecurityUtils.currentUser().userId();
        Page<Notification> page = unreadOnly
                ? repository.findByUserIdAndChannelAndReadAtIsNull(userId, Channel.IN_APP, pageable)
                : repository.findByUserIdAndChannel(userId, Channel.IN_APP, pageable);
        return page.map(NotificationResponse::from);
    }

    @Transactional(readOnly = true)
    public long unreadCount() {
        return repository.countByUserIdAndChannelAndReadAtIsNull(
                SecurityUtils.currentUser().userId(), Channel.IN_APP);
    }

    @Transactional
    public NotificationResponse markRead(UUID id) {
        Notification notification = repository.findByIdAndUserId(id, SecurityUtils.currentUser().userId())
                .orElseThrow(() -> new ResourceNotFoundException("Notification", id));
        if (notification.getReadAt() == null) {
            notification.setReadAt(Instant.now());
            notification.setNotificationStatus(NotificationStatus.READ);
        }
        return NotificationResponse.from(notification);
    }

    @Transactional
    public int markAllRead() {
        return repository.markAllRead(
                SecurityUtils.currentUser().userId(), Channel.IN_APP, Instant.now(), NotificationStatus.READ);
    }
}