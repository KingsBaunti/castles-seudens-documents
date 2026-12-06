package com.castles.seudensdocuments.aplication.security.controller;


import com.castles.seudensdocuments.aplication.security.dto.LoginRequest;
import com.castles.seudensdocuments.aplication.security.dto.LoginResponse;
import com.castles.seudensdocuments.aplication.security.model.User;
import com.castles.seudensdocuments.aplication.security.service.JwtService;
import com.castles.seudensdocuments.aplication.security.service.LoginService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController

@RequiredArgsConstructor
@RequestMapping("api/login")
public class LoginController {


    public static final String API_LOGIN_PATH = "/api/login";

    private final LoginService loginService;

    @PostMapping
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request){


        return loginService.login(request);

    }




}
