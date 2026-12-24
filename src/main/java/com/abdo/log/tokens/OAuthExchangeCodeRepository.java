package com.abdo.log.tokens;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;

public interface OAuthExchangeCodeRepository extends JpaRepository<OAuthExchangeCode, Long> {

    Optional<OAuthExchangeCode> findByCodeHash(String codeHash);

    long deleteByExpiresAtBefore(Instant cutoff);
}