package com.castles.seudensdocuments.aplication.security.dao;

import com.castles.seudensdocuments.aplication.security.model.StoredToken;
import com.castles.seudensdocuments.aplication.security.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface StoredTokenRepository extends JpaRepository<StoredToken, UUID> {

    @Query("""
            select account
            from StoredToken storedToken
            join storedToken.user account
            where storedToken.jti = :jti
              and account.id = :userId
              and storedToken.expiresAt > :now
            """)
    Optional<User> findUserWithActiveToken(
            @Param("jti") UUID jti,
            @Param("userId") Long userId,
            @Param("now") Instant now
    );


}
