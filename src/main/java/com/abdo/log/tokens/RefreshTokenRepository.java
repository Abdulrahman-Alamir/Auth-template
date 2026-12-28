package com.abdo.log.tokens;

import com.abdo.log.Appuser.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);


    @Query("SELECT r FROM RefreshToken r JOIN FETCH r.user WHERE r.tokenHash = :tokenHash")
Optional<RefreshToken> findByTokenHashWithUser(@Param("tokenHash") String tokenHash);
    @Modifying(flushAutomatically = true)
@Query("""
    UPDATE RefreshToken r
    SET r.revoked = true
    WHERE r.id = :id AND r.revoked = false
""")
int claim(@Param("id") Long id);

    
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE RefreshToken r
        SET r.revoked = true
        WHERE r.user = :user AND r.revoked = false
    """)
    int revokeAllActiveByUser(@Param("user") AppUser user);
}
