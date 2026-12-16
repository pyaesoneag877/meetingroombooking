package com.example.meetingroombooking.support;

import com.example.meetingroombooking.common.exception.StorageException;
import com.example.meetingroombooking.common.storage.ImageStorage;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
@Profile("test")
public class FakeImageStorage implements ImageStorage {

    private final List<String> deletedKeys = new CopyOnWriteArrayList<>();
    private volatile boolean failDeletes;

    /** Simulates an outage of the image storage: every delete fails while this is on. */
    public void setFailDeletes(boolean failDeletes) {
        this.failDeletes = failDeletes;
    }

    @Override
    public StoredImage upload(String fileName, byte[] content, String contentType, String folder) {
        String key = "fake-" + UUID.randomUUID();
        return new StoredImage("https://fake.test/" + key + "/" + fileName, key);
    }

    @Override
    public void delete(String storageKey) {
        if (failDeletes) {
            throw new StorageException("simulated storage outage");
        }
        deletedKeys.add(storageKey);
    }

    @Override
    public String thumbnailUrl(String imageUrl, int width) {
        return imageUrl + "?w=" + width;
    }

    public List<String> deletedKeys() {
        return deletedKeys;
    }
}