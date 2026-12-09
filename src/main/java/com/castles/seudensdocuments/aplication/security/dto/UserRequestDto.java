package com.castles.seudensdocuments.aplication.security.dto;



import jakarta.validation.constraints.*;
import lombok.Data;

import java.util.Set;

@Data
public class UserRequestDto {

    @NotBlank(message = "username обязателен")
    @Size(min = 1, max = 100, message = "username должен быть от 1 до 100 символов")
    private String username;

    @NotBlank(message = "пароль обязателен")
    @Size(min = 6, max = 255, message = "пароль должен быть от 6 до 255 символов")
    @Pattern(
            regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@$!%*?&]).+$",
            message = "Пароль должен содержать по одной строчной и заглавной латинской букве, цифре и спецсимволу"
    )
    private String password;

    @NotNull(message = "статус enabled обязателен")
    private Boolean enabled;

    @NotNull(message = "статус accountNonExpired обязателен")
    private Boolean accountNonExpired;

    @NotNull(message = "статус accountNonLocked обязателен")
    private Boolean accountNonLocked;

    @NotNull(message = "статус credentialNonExpired обязателен")
    private Boolean credentialNonExpired;

    @NotEmpty(message = "Необходимо указать хотя бы одну роль")
    private Set<@NotBlank(message = "Роль не может быть пустой") String> roles;

}
