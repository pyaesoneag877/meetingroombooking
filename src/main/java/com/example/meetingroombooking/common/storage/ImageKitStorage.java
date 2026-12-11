package com.example.meetingroombooking.common.storage;

import com.example.meetingroombooking.common.exception.StorageException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.Map;

@Slf4j
@Component
@Profile("!test")
public class ImageKitStorage implements ImageStorage {

    private final RestClient restClient;
    private final String privateKey;
    private final String uploadUrl;
    private final String apiUrl;

    public ImageKitStorage(@Value("${app.storage.imagekit.private-key:}") String privateKey,
                           @Value("${app.storage.imagekit.upload-url}") String uploadUrl,
                           @Value("${app.storage.imagekit.api-url}") String apiUrl) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(30));

        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
        this.privateKey = privateKey;
        this.uploadUrl = uploadUrl;
        this.apiUrl = apiUrl;
    }

    @Override
    public StoredImage upload(String fileName, byte[] content, String contentType, String folder) {
        requireConfigured();

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return fileName;
            }
        });
        body.add("fileName", fileName);
        body.add("folder", folder);

        Map<String, Object> response;
        try {
            response = restClient.post()
                    .uri(uploadUrl)
                    .headers(headers -> headers.setBasicAuth(privateKey, ""))
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {
                    });
        } catch (RestClientException ex) {
            log.error("ImageKit upload failed: {}", ex.getMessage());
            throw new StorageException("Image storage is currently unavailable");
        }

        String url = stringValue(response, "url");
        String fileId = stringValue(response, "fileId");
        if (url == null || fileId == null) {
            log.error("ImageKit upload returned an unexpected response");
            throw new StorageException("Image storage returned an unexpected response");
        }
        return new StoredImage(url, fileId);
    }

    @Override
    public void delete(String storageKey) {
        requireConfigured();
        try {
            restClient.delete()
                    .uri(apiUrl + "/files/{fileId}", storageKey)
                    .headers(headers -> headers.setBasicAuth(privateKey, ""))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                return; // already gone
            }
            log.error("ImageKit delete failed with status {}", ex.getStatusCode().value());
            throw new StorageException("Image storage is currently unavailable");
        } catch (RestClientException ex) {
            log.error("ImageKit delete failed: {}", ex.getMessage());
            throw new StorageException("Image storage is currently unavailable");
        }
    }

    @Override
    public String thumbnailUrl(String imageUrl, int width) {
        return imageUrl + "?tr=w-" + width;
    }

    private void requireConfigured() {
        if (privateKey == null || privateKey.isBlank()) {
            throw new StorageException("Image storage is not configured (IMAGEKIT_PRIVATE_KEY is missing)");
        }
    }

    private static String stringValue(Map<String, Object> map, String key) {
        Object value = map == null ? null : map.get(key);
        return value instanceof String text ? text : null;
    }
}