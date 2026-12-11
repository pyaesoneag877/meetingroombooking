package com.example.meetingroombooking.common.storage;

import com.example.meetingroombooking.common.exception.BadRequestException;
import com.example.meetingroombooking.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@Component
public class ImageFileValidator {

    public static final long MAX_BYTES = 2L * 1024 * 1024;

    public record ValidatedImage(byte[] content, String extension, String contentType) {
    }

    public ValidatedImage validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Image file is required");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new BusinessException(HttpStatus.valueOf(413), "FILE_TOO_LARGE",
                    "Image must be at most 2 MB");
        }

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException ex) {
            throw new BadRequestException("Could not read the uploaded file");
        }

        // the declared Content-Type and file name are not trusted: detect the type from the bytes
        if (isJpeg(content)) {
            return new ValidatedImage(content, "jpg", "image/jpeg");
        }
        if (isPng(content)) {
            return new ValidatedImage(content, "png", "image/png");
        }
        if (isWebp(content)) {
            return new ValidatedImage(content, "webp", "image/webp");
        }
        throw new BadRequestException("Only JPEG, PNG and WebP images are allowed");
    }

    private static boolean isJpeg(byte[] b) {
        return b.length >= 3
                && (b[0] & 0xFF) == 0xFF
                && (b[1] & 0xFF) == 0xD8
                && (b[2] & 0xFF) == 0xFF;
    }

    private static boolean isPng(byte[] b) {
        return b.length >= 8
                && (b[0] & 0xFF) == 0x89
                && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A;
    }

    private static boolean isWebp(byte[] b) {
        return b.length >= 12
                && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }
}