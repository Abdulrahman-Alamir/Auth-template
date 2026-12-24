package com.abdo.log.tokens;

import com.abdo.log.Appuser.AppUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class OAuthExchangeCodeService {

    private final OAuthExchangeCodeRepository repository;
    private final long ttlSeconds;
    private final SecureRandom secureRandom = new SecureRandom();

    public OAuthExchangeCodeService(
            OAuthExchangeCodeRepository repository,
            @Value("${app.oauth2.exchange-code-ttl-seconds:60}") long ttlSeconds
    ) {
        this.repository = repository;
        this.ttlSeconds = ttlSeconds;
    }

    @Transactional
    public String issue(AppUser user) {
        String rawCode = generateRawCode();
        Instant now = Instant.now();

        OAuthExchangeCode entity = OAuthExchangeCode.builder()
                .codeHash(sha256(rawCode))
                .user(user)
                .createdAt(now)
                .expiresAt(now.plusSeconds(ttlSeconds))
                .used(false)
                .build();

        repository.save(entity);
        return rawCode;
    }

    @Transactional
    public AppUser consume(String rawCode) {
        String hash = sha256(rawCode);
        OAuthExchangeCode entity = repository.findByCodeHash(hash)
                .orElseThrow(() -> new IllegalArgumentException("Invalid OAuth exchange code"));

        Instant now = Instant.now();

        if (entity.isUsed()) {
            throw new IllegalStateException("OAuth exchange code already used");
        }

        if (entity.getExpiresAt().isBefore(now)) {
            entity.setUsed(true);
            entity.setUsedAt(now);
            repository.save(entity);
            throw new IllegalArgumentException("OAuth exchange code expired");
        }

        entity.setUsed(true);
        entity.setUsedAt(now);
        repository.save(entity);

        return entity.getUser();
    }

    private String generateRawCode() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to hash OAuth exchange code", e);
        }
    }
}