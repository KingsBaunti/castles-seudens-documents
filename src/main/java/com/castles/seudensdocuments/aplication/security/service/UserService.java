package com.castles.seudensdocuments.aplication.security.service;

import com.castles.seudensdocuments.aplication.security.dao.RoleRepository;
import com.castles.seudensdocuments.aplication.security.dao.UserRepository;
import com.castles.seudensdocuments.aplication.security.dto.UserRequestDto;
import com.castles.seudensdocuments.aplication.security.dto.UserResponseDto;
import com.castles.seudensdocuments.aplication.security.exception.InvalidRoleException;
import com.castles.seudensdocuments.aplication.security.exception.UsernameAlreadyExistsException;
import com.castles.seudensdocuments.aplication.security.mapper.UserMapper;
import com.castles.seudensdocuments.aplication.security.model.Role;
import com.castles.seudensdocuments.aplication.security.model.User;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public ResponseEntity<UserResponseDto> createUser(UserRequestDto requestDto){

        if(userRepository.existsByUsername(requestDto.getUsername())){
            throw new UsernameAlreadyExistsException(requestDto.getUsername());
        }


        Set<String> rolesString = requestDto.getRoles();
        Set<Role> roles = new HashSet<>();

        for(String roleString : rolesString){
            if(roleRepository.existsRolesByName(roleString)){
                roles.add(roleRepository.getRoleByName(roleString));
            }else{
                throw new InvalidRoleException(roleString);
            }
        }

        User user = userMapper.toEntity(requestDto);
        user.setRoles(roles);
        user.setPassword(passwordEncoder.encode(requestDto.getPassword()));

        User savedUser = userRepository.saveAndFlush(user);

        return ResponseEntity.ok(userMapper.toResponseDto(savedUser));

    }

}
