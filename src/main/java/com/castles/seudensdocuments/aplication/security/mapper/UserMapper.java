package com.castles.seudensdocuments.aplication.security.mapper;


import com.castles.seudensdocuments.aplication.security.dto.UserRequestDto;
import com.castles.seudensdocuments.aplication.security.dto.UserResponseDto;
import com.castles.seudensdocuments.aplication.security.model.Role;
import com.castles.seudensdocuments.aplication.security.model.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import org.mapstruct.NullValuePropertyMappingStrategy;

import java.util.Set;
import java.util.stream.Collectors;

@Mapper(
        componentModel = "spring",
        nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE
)
public interface UserMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "roles", ignore = true)
    @Mapping(target = "password", ignore = true)
    User toEntity(UserRequestDto userRequestDto);

    @Mapping(target = "roles", source = "roles", qualifiedByName = "roleNames")
    UserResponseDto toResponseDto(User userEntity);



    @Named("roleNames")
    default Set<String> roleNames(Set<Role> roles){
        if(roles == null){
            return Set.of();
        }

        return roles.stream()
                .map(Role::getName)
                .collect(Collectors.toSet());
    }

}
