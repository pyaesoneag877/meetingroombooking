package com.example.meetingroombooking.booking.rsvp;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/** Signs and checks the link a guest uses to answer an invitation: {@code <participantId>.<signature>}. */
@Component
public class RsvpTokenService {

    private static final int UUID_LENGTH = 36;
    private static final int MAX_TOKEN_LENGTH = 200;

    private final SecretKeySpec key;

    public RsvpTokenService(@Value("${app.rsvp.secret}") String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("app.rsvp.secret must be at least 32 bytes long");
        }
        this.key = new SecretKeySpec(bytes, "HmacSHA256");
    }

    public String create(UUID participantId) {
        String id = participantId.toString();
        return id + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(mac(id));
    }

    /** @return the participant the token was issued for, or empty when it is malformed or was not signed by us */
    public Optional<UUID> verify(String token) {
        if (token == null || token.length() > MAX_TOKEN_LENGTH
                || token.length() <= UUID_LENGTH + 1 || token.charAt(UUID_LENGTH) != '.') {
            return Optional.empty();
        }
        String idPart = token.substring(0, UUID_LENGTH);
        UUID id;
        byte[] signature;
        try {
            id = UUID.fromString(idPart);
            signature = Base64.getUrlDecoder().decode(token.substring(UUID_LENGTH + 1));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
        // UUID.fromString is lenient about the format; only the canonical form is ever issued
        if (!id.toString().equals(idPart)) {
            return Optional.empty();
        }
        return MessageDigest.isEqual(mac(idPart), signature) ? Optional.of(id) : Optional.empty();
    }

    private byte[] mac(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HmacSHA256 is not available", ex);
        }
    }
}