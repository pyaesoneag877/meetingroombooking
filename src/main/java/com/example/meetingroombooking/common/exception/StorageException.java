package com.example.meetingroombooking.common.exception;

import org.springframework.http.HttpStatus;

public class StorageException extends BusinessException {

    public StorageException(String message) {
        super(HttpStatus.BAD_GATEWAY, "STORAGE_ERROR", message);
    }
}