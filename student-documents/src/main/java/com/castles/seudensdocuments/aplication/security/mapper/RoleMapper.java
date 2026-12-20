package com.castles.seudensdocuments.aplication.security.mapper;


import com.castles.seudensdocuments.aplication.security.dto.RoleRequestDto;
import com.castles.seudensdocuments.aplication.security.dto.RoleResponseDto;
import com.castles.seudensdocuments.aplication.security.model.Role;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.NullValuePropertyMappingStrategy;

@Mapper(
        componentModel = "spring",
        nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE
)
public interface RoleMapper {

    @Mapping(target = "id", ignore = true)
    Role toEntity(RoleRequestDto dto);

    RoleResponseDto toDto(Role entity);

}
