package com.castles.seudensdocuments.aplication.security.model;

import jakarta.persistence.*;
import lombok.*;
import jakarta.persistence.Id;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "stored_token")
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@Setter
public class StoredToken {

    @Id
    @Column(nullable = false)
    private UUID jti;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false
    )
    private User user;

    private Instant expiresAt;



}
