package com.example.meetingroombooking.room.service;

import com.example.meetingroombooking.common.enums.Status;
import com.example.meetingroombooking.common.exception.BadRequestException;
import com.example.meetingroombooking.common.exception.ConflictException;
import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import com.example.meetingroombooking.common.security.AuthenticatedUser;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.common.storage.FileDeletionService;
import com.example.meetingroombooking.common.storage.ImageFileValidator;
import com.example.meetingroombooking.common.storage.ImageStorage;
import com.example.meetingroombooking.room.dto.ImageResponse;
import com.example.meetingroombooking.room.entity.MeetingRoom;
import com.example.meetingroombooking.room.entity.MeetingRoomImage;
import com.example.meetingroombooking.room.repository.MeetingRoomImageRepository;
import com.example.meetingroombooking.room.repository.MeetingRoomRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class MeetingRoomImageService {

    private static final int MAX_IMAGES_PER_ROOM = 5;
    private static final int THUMBNAIL_WIDTH = 400;

    private final MeetingRoomImageRepository imageRepository;
    private final MeetingRoomRepository roomRepository;
    private final ImageStorage imageStorage;
    private final ImageFileValidator imageFileValidator;
    private final FileDeletionService fileDeletionService;

    @Transactional(readOnly = true)
    public List<ImageResponse> list(UUID roomId) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        MeetingRoom room = roomRepository.findByIdAndBranchOrganizationId(roomId, actor.organizationId())
                .filter(found -> actor.isAdmin() || found.getStatus() == Status.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting room", roomId));
        return imageRepository.findByRoomOrdered(room.getId()).stream()
                .map(image -> toResponse(image, room.getId()))
                .toList();
    }

    @Transactional
    public ImageResponse upload(UUID roomId, MultipartFile file) {
        MeetingRoom room = findRoomInOrganization(roomId);
        ImageFileValidator.ValidatedImage validated = imageFileValidator.validate(file);

        long existing = imageRepository.countByMeetingRoomId(room.getId());
        if (existing >= MAX_IMAGES_PER_ROOM) {
            throw new ConflictException("A room can have at most " + MAX_IMAGES_PER_ROOM + " images");
        }

        String folder = "/meeting-rooms/" + SecurityUtils.currentOrganizationId();
        String fileName = UUID.randomUUID() + "." + validated.extension();
        ImageStorage.StoredImage stored =
                imageStorage.upload(fileName, validated.content(), validated.contentType(), folder);

        // if the database transaction fails after the upload, remove the orphaned file
        onRollback(() -> deleteQuietly(stored.storageKey()));

        MeetingRoomImage image = new MeetingRoomImage();
        image.setMeetingRoom(room);
        image.setImageUrl(stored.url());
        image.setStorageKey(stored.storageKey());
        image.setPrimaryImage(existing == 0);
        image.setSortOrder(imageRepository.findMaxSortOrder(room.getId()) + 1);
        return toResponse(imageRepository.saveAndFlush(image), room.getId());
    }

    @Transactional
    public ImageResponse setPrimary(UUID roomId, UUID imageId) {
        MeetingRoom room = findRoomInOrganization(roomId);
        MeetingRoomImage image = findImage(imageId, room.getId());

        if (!image.isPrimaryImage()) {
            imageRepository.clearPrimary(room.getId());
            // the bulk update clears the persistence context, so load the image again
            image = findImage(imageId, room.getId());
            image.setPrimaryImage(true);
        }
        return toResponse(image, room.getId());
    }

    @Transactional
    public List<ImageResponse> reorder(UUID roomId, List<UUID> imageIds) {
        MeetingRoom room = findRoomInOrganization(roomId);
        List<MeetingRoomImage> images = imageRepository.findByRoomOrdered(room.getId());

        Map<UUID, MeetingRoomImage> byId = new HashMap<>();
        images.forEach(image -> byId.put(image.getId(), image));
        if (imageIds.size() != images.size() || !byId.keySet().equals(new HashSet<>(imageIds))) {
            throw new BadRequestException("imageIds must list every image of the room exactly once");
        }

        for (int position = 0; position < imageIds.size(); position++) {
            byId.get(imageIds.get(position)).setSortOrder(position);
        }
        return imageIds.stream()
                .map(id -> toResponse(byId.get(id), room.getId()))
                .toList();
    }

    @Transactional
    public void delete(UUID roomId, UUID imageId) {
        MeetingRoom room = findRoomInOrganization(roomId);
        MeetingRoomImage image = findImage(imageId, room.getId());
        boolean wasPrimary = image.isPrimaryImage();
        String storageKey = image.getStorageKey();

        imageRepository.delete(image);
        imageRepository.flush();

        if (wasPrimary) {
            imageRepository.findFirstByMeetingRoomIdOrderBySortOrderAscCreatedAtAsc(room.getId())
                    .ifPresent(next -> next.setPrimaryImage(true));
        }
        // only touch the remote file once the database change is committed
        afterCommit(() -> deleteQuietly(storageKey));
    }

    private MeetingRoom findRoomInOrganization(UUID roomId) {
        return roomRepository.findByIdAndBranchOrganizationId(roomId, SecurityUtils.currentOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Meeting room", roomId));
    }

    private MeetingRoomImage findImage(UUID imageId, UUID roomId) {
        return imageRepository.findByIdAndMeetingRoomId(imageId, roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Image", imageId));
    }

    private ImageResponse toResponse(MeetingRoomImage image, UUID roomId) {
        return new ImageResponse(
                image.getId(),
                roomId,
                image.getImageUrl(),
                imageStorage.thumbnailUrl(image.getImageUrl(), THUMBNAIL_WIDTH),
                image.isPrimaryImage(),
                image.getSortOrder(),
                image.getCreatedAt());
    }

    private void deleteQuietly(String storageKey) {
        try {
            imageStorage.delete(storageKey);
        } catch (RuntimeException ex) {
            log.warn("Could not delete stored image {}: {}", storageKey, ex.getMessage());
            try {
                // the retry job will try again later
                fileDeletionService.remember(storageKey, ex.getMessage());
            } catch (RuntimeException rememberFailure) {
                log.error("Could not schedule a retry for stored image {}", storageKey, rememberFailure);
            }
        }
    }

    private void onRollback(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    action.run();
                }
            }
        });
    }

    private void afterCommit(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }
}