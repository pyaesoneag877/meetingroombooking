package com.example.meetingroombooking.room.dto;

import java.time.Instant;
import java.util.UUID;

public record ImageResponse(
        UUID id,
        UUID roomId,
        String url,
        String thumbnailUrl,
        boolean primary,
        int sortOrder,
        Instant createdAt) {
}