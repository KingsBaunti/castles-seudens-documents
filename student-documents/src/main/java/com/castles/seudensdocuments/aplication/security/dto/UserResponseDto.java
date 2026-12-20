package com.castles.seudensdocuments.aplication.security.dto;


import lombok.Data;

import java.util.Set;

@Data
public class UserResponseDto {

    private Long id;
    private String username;
    private boolean enabled;
    private boolean accountNonExpired;
    private boolean accountNonLocked;
    private boolean credentialNonExpired;
    private Set<String> roles;


}
