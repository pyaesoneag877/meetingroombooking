package com.example.meetingroombooking.booking;

import com.example.meetingroombooking.booking.rsvp.RsvpTokenService;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RsvpTokenServiceTest {

    private static final String SECRET = "test-rsvp-secret-test-rsvp-secret-1234";

    private final RsvpTokenService service = new RsvpTokenService(SECRET);

    @Test
    void aTokenVerifiesToTheParticipantItWasIssuedFor() {
        UUID id = UUID.randomUUID();
        String token = service.create(id);

        assertEquals(Optional.of(id), service.verify(token));
        assertEquals(80, token.length());
        // creating it again gives the same link, so every email of an invitation carries the same one
        assertEquals(token, service.create(id));
    }

    @Test
    void forgedOrMalformedTokensAreRejected() {
        UUID id = UUID.randomUUID();
        String token = service.create(id);
        String otherSignature = service.create(UUID.randomUUID()).substring(37);
        char last = token.charAt(token.length() - 1);

        assertEquals(Optional.empty(), service.verify(null));
        assertEquals(Optional.empty(), service.verify(""));
        assertEquals(Optional.empty(), service.verify("garbage"));
        assertEquals(Optional.empty(), service.verify(id + "."));
        assertEquals(Optional.empty(), service.verify(id + ".not*base64"));
        assertEquals(Optional.empty(), service.verify(token.substring(0, token.length() - 1) + (last == 'A' ? 'B' : 'A')));
        // the signature of somebody else's invitation
        assertEquals(Optional.empty(), service.verify(id + "." + otherSignature));
        // a different, still valid looking id in front of a genuine signature
        assertEquals(Optional.empty(), service.verify(UUID.randomUUID() + token.substring(36)));
        assertEquals(Optional.empty(), service.verify(token.toUpperCase()));
        assertEquals(Optional.empty(), service.verify(token + "x".repeat(300)));
    }

    @Test
    void aTokenIsOnlyValidForTheSecretThatSignedIt() {
        UUID id = UUID.randomUUID();
        String token = service.create(id);

        assertEquals(Optional.empty(), new RsvpTokenService("another-secret-another-secret-123456").verify(token));
    }

    @Test
    void aShortSecretIsRefused() {
        assertThrows(IllegalStateException.class, () -> new RsvpTokenService("too-short"));
    }
}