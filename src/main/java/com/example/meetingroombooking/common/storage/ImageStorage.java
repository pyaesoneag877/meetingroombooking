package com.example.meetingroombooking.common.storage;

public interface ImageStorage {

    record StoredImage(String url, String storageKey) {
    }

    StoredImage upload(String fileName, byte[] content, String contentType, String folder);

    void delete(String storageKey);

    String thumbnailUrl(String imageUrl, int width);
}