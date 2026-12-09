package com.castles.seudensdocuments.aplication.security.dao;

import com.castles.seudensdocuments.aplication.security.model.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RoleRepository extends JpaRepository<Role, Long> {

    Optional<Role> findByName(String name);

    boolean existsRolesByName(String name);

    Role getRoleByName(String name);
}
