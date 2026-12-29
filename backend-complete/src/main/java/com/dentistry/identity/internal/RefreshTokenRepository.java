package com.dentistry.identity.internal;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    @Query("select t.userId from RefreshToken t where t.tokenHash = :hash")
    Optional<Long> findUserId(String hash);

    Optional<RefreshToken> findByTokenHash(String hash);

    @Modifying
    @Query("delete from RefreshToken t where t.loginId = :loginId")
    void deleteLogin(UUID loginId);

    @Modifying
    @Query("delete from RefreshToken t where t.userId = :userId")
    void deleteAllOf(long userId);

    @Modifying
    @Query("delete from RefreshToken t where t.userId = :userId and t.loginId <> :loginId")
    void deleteOtherLogins(long userId, UUID loginId);

    @Modifying
    @Query("delete from RefreshToken t where t.expiresAt <= :now")
    void deleteExpired(Instant now);
}
