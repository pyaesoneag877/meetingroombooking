package com.example.meetingroombooking.common.storage;

import com.example.meetingroombooking.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "pending_file_deletions")
public class PendingFileDeletion extends BaseEntity {

    @Column(name = "storage_key", nullable = false, length = 255)
    private String storageKey;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "last_error", length = 500)
    private String lastError;
}