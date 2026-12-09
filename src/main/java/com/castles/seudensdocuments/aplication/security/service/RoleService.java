package com.castles.seudensdocuments.aplication.security.service;


import com.castles.seudensdocuments.aplication.security.dao.RoleRepository;
import com.castles.seudensdocuments.aplication.security.dto.RoleRequestDto;
import com.castles.seudensdocuments.aplication.security.dto.RoleResponseDto;
import com.castles.seudensdocuments.aplication.security.mapper.RoleMapper;
import com.castles.seudensdocuments.aplication.security.model.Role;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RoleService {

    private final RoleRepository roleRepository;
    private final RoleMapper roleMapper;

    @Transactional
    public ResponseEntity<RoleResponseDto> createRole(RoleRequestDto newRole){

        if(newRole.getName().isBlank()){
            return ResponseEntity.badRequest().build();
        }

        if(roleRepository.findByName(newRole.getName()).isEmpty()){

            Role createdRole = roleRepository.save(roleMapper.toEntity(newRole));

            return ResponseEntity.status(HttpStatus.CREATED).body(roleMapper.toDto(createdRole));

        } else {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }

    }

}
