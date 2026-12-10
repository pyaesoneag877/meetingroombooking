package com.example.meetingroombooking.auth.service;

import com.example.meetingroombooking.auth.entity.RefreshToken;
import com.example.meetingroombooking.auth.repository.RefreshTokenRepository;
import com.example.meetingroombooking.common.exception.UnauthorizedException;
import com.example.meetingroombooking.common.security.JwtProperties;
import com.example.meetingroombooking.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtProperties jwtProperties;

    public record RotatedToken(User user, String rawToken) {
    }

    @Transactional
    public String issue(User user) {
        String rawToken = generateRawToken();

        RefreshToken token = new RefreshToken();
        token.setUser(user);
        token.setTokenHash(hash(rawToken));
        token.setExpiresAt(Instant.now().plus(Duration.ofDays(jwtProperties.refreshTokenDays())));
        refreshTokenRepository.save(token);

        return rawToken;
    }

    // noRollbackFor: the "revoke all tokens" on reuse detection must be committed even though we throw
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public RotatedToken rotate(String rawToken) {
        RefreshToken current = refreshTokenRepository.findByTokenHash(hash(rawToken))
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));
        Instant now = Instant.now();

        if (current.getRevokedAt() != null) {
            refreshTokenRepository.revokeAllByUserId(current.getUser().getId(), now);
            throw new UnauthorizedException("Refresh token has already been used");
        }
        if (current.getExpiresAt().isBefore(now)) {
            throw new UnauthorizedException("Refresh token has expired");
        }

        current.setRevokedAt(now);
        User user = current.getUser();
        String newRawToken = issue(user);
        return new RotatedToken(user, newRawToken);
    }

    @Transactional
    public void revoke(String rawToken) {
        refreshTokenRepository.findByTokenHash(hash(rawToken))
                .filter(token -> token.getRevokedAt() == null)
                .ifPresent(token -> token.setRevokedAt(Instant.now()));
    }

    @Transactional
    public void revokeAll(UUID userId) {
        refreshTokenRepository.revokeAllByUserId(userId, Instant.now());
    }

    private static String generateRawToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }
}