package com.abdo.log.tokens;

import com.abdo.log.Appuser.AppUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    private final RefreshTokenRepository repository;
    private final long refreshTokenDays;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshTokenService(
            RefreshTokenRepository repository,
            @Value("${app.jwt.refresh-token-days:14}") long refreshTokenDays
    ) {
        this.repository = repository;
        this.refreshTokenDays = refreshTokenDays;
    }

    public record IssuedRefreshToken(String rawToken, RefreshToken entity) {}

    @Transactional
    public IssuedRefreshToken issue(AppUser user) {
        String raw = generateRawToken();
        Instant now = Instant.now();

        RefreshToken entity = RefreshToken.builder()
                .tokenHash(sha256(raw))
                .user(user)
                .createdAt(now)
                .expiresAt(now.plus(refreshTokenDays, ChronoUnit.DAYS))
                .revoked(false)
                .build();

        repository.save(entity);
        return new IssuedRefreshToken(raw, entity);
    }

    @Transactional(noRollbackFor = {IllegalStateException.class, IllegalArgumentException.class})
    public IssuedRefreshToken rotate(String rawRefreshToken) {
        String hash = sha256(rawRefreshToken);
        RefreshToken existing = repository.findByTokenHashWithUser(hash)
                .orElseThrow(() -> new IllegalArgumentException("Invalid refresh token"));

        AppUser user = existing.getUser();
        if (!user.isEnabled()) {
            throw new DisabledException("Account is disabled");
        }
        if (!user.isAccountNonLocked()) {
            throw new LockedException("Account is locked");
        }

        if (existing.isRevoked()) {
            if (existing.getReplacedByHash() != null) {
                revokeAllActive(user);
                throw new IllegalStateException("Refresh token reuse detected; all sessions revoked");
            }
            throw new IllegalArgumentException("Invalid refresh token");
        }

        if (existing.getExpiresAt().isBefore(Instant.now())) {
            repository.claim(existing.getId());
            existing.setRevoked(true);
            throw new IllegalArgumentException("Refresh token expired");
        }

        int claimed = repository.claim(existing.getId());
        if (claimed != 1) {
            revokeAllActive(user);
            throw new IllegalStateException("Refresh token reuse or concurrent rotation detected");
        }

        existing.setRevoked(true);
        IssuedRefreshToken next = issue(user);
        existing.setReplacedByHash(next.entity().getTokenHash());
        repository.save(existing);

        return next;
    }

    private void revokeAllActive(AppUser user) {
        int revokedCount = repository.revokeAllActiveByUser(user);
        log.warn("Revoked {} active refresh tokens for user {}", revokedCount, user.getId());
    }

    @Transactional
    public void revoke(String rawRefreshToken) {
        repository.findByTokenHash(sha256(rawRefreshToken))
                .ifPresent(token -> repository.claim(token.getId()));
    }

    @Transactional
    public void revokeAll(AppUser user) {
        revokeAllActive(user);
    }

    private String generateRawToken() {
        byte[] bytes = new byte[48];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to hash token", e);
        }
    }
}
