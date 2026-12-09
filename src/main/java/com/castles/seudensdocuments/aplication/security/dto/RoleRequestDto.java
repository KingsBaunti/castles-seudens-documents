package com.castles.seudensdocuments.aplication.security.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RoleRequestDto {

    @NotBlank(message = "Требуется имя")
    @Size(min = 1, max = 50, message = "Имя должно быть от 1 до 50 символов")
    private String name;
}
