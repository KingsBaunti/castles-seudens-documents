package com.castles.seudensdocuments.aplication.security.service;

import com.castles.seudensdocuments.aplication.security.dto.LoginRequest;
import com.castles.seudensdocuments.aplication.security.dto.LoginResponse;
import com.castles.seudensdocuments.aplication.security.model.User;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AccountStatusException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class LoginService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public ResponseEntity<?> login(LoginRequest request){
        Authentication authentication;
        try{
            //Отдаём Spring логин и пароль, чтобы он сверил пароль с BCrypt-хешем в БД
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(
                            request.getUsername(),
                            request.getPassword()
                    )
            );
        } catch(BadCredentialsException | AccountStatusException ex){
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Неверный логин или пароль"));
        }

        //Записываем токен
        User user = (User) authentication.getPrincipal();
        LoginResponse response = jwtService.issueToken(user.getId());

        //Высылаем в ответ токен, не кэшируя его
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(response);
    }
}
