package com.castles.seudensdocuments.aplication.security.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LoginRequest {

    @NotBlank(message = "username обязателен")
    private String username;

    @NotEmpty(message = "password обязателен")
    private String password;

}
