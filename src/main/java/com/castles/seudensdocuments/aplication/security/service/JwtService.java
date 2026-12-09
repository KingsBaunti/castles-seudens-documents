package com.castles.seudensdocuments.aplication.security.service;


import com.castles.seudensdocuments.aplication.security.dao.StoredTokenRepository;
import com.castles.seudensdocuments.aplication.security.dao.UserRepository;
import com.castles.seudensdocuments.aplication.security.dto.LoginResponse;
import com.castles.seudensdocuments.aplication.security.model.StoredToken;
import com.castles.seudensdocuments.aplication.security.model.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.transaction.Transactional;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import lombok.Setter;
import org.bouncycastle.util.encoders.Base64;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AccountStatusUserDetailsChecker;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Getter
@Setter
public class JwtService {


    private final StoredTokenRepository storedTokenRepository;
    private final UserRepository userRepository;
    private final AccountStatusUserDetailsChecker accountStatusChecker = new AccountStatusUserDetailsChecker();
    private Duration tokenTtl;
    private SecretKey signingKey;
    private JwtParser jwtParser;

    @Autowired
    void configureJwt(
            @Value("${app.jwt.ttl}") Duration tokenTtl,
            @Value("${app.jwt.secret-base64}") String secretBase64
    ){

        if(tokenTtl.isZero() || tokenTtl.isNegative() || tokenTtl.getNano() != 0){
            throw new IllegalArgumentException("app.jwt <= 0");
        }

        byte[] keyBytes = Base64.decode(secretBase64);
        if (keyBytes.length < 64){
            throw new IllegalArgumentException(
                    "app.jwt.secret-base64 must decode to at least 64 bytes for HS512"
            );
        }

        this.tokenTtl = tokenTtl;
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        this.jwtParser = Jwts.parser()
                .verifyWith(signingKey)
                .sig().clear().add(Jwts.SIG.HS512).and()
                .build();


    }



    //Выпускаем JWT после проверки пароля и сохраняем запись о нём
    @Transactional
    public LoginResponse issueToken(Long userId){

        UUID jti = UUID.randomUUID();
        Instant issueAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant expirationAt = issueAt.plus(this.tokenTtl);

        String token = Jwts.builder()
                .subject(userId.toString())
                .id(jti.toString())
                .issuedAt(Date.from(issueAt))
                .expiration(Date.from(expirationAt))
                .signWith(signingKey, Jwts.SIG.HS512)
                .compact();

        User user = userRepository.getReferenceById(userId);
        storedTokenRepository.save(new StoredToken(jti, user, expirationAt));

        return new LoginResponse(token, expirationAt);
    }

    @Transactional
    public User authenticate(String token){
        Claims claims = jwtParser.parseSignedClaims(token).getPayload();
        Instant now = Instant.now();

        if(claims.getExpiration() == null
            || !claims.getExpiration().toInstant().isAfter(now)
            || claims.getId() == null
            || claims.getSubject() == null){
            throw new BadCredentialsException("Invalid bearer token");
        }

        UUID jti = UUID.fromString(claims.getId());
        Long userId = Long.valueOf(claims.getSubject());

        User user = storedTokenRepository.findUserWithActiveToken(jti, userId, now)
                .orElseThrow(() -> new BadCredentialsException("Invalid bearer token"));

        accountStatusChecker.check(user);
        return user;
    }



}
