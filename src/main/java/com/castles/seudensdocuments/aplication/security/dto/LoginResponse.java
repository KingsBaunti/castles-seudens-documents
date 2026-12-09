package com.castles.seudensdocuments.aplication.security.dto;

import java.time.Instant;

public record LoginResponse(String token, Instant expirationAt) {
}
