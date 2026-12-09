package com.castles.seudensdocuments.aplication.security.config;

import com.castles.seudensdocuments.aplication.security.dao.RoleRepository;
import com.castles.seudensdocuments.aplication.security.dao.UserRepository;
import com.castles.seudensdocuments.aplication.security.model.Role;
import com.castles.seudensdocuments.aplication.security.model.User;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Set;

@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
public class AdminUserInitializer implements ApplicationRunner {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.security.admin.username}")
    private String adminUsername;

    @Value("${app.security.admin.password}")
    private String adminPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args){
        Role adminRole = ensureRole("ROLE_ADMIN");
        ensureRole("ROLE_USER");

        if(userRepository.existsByUsername(adminUsername)){
            log.debug("Admin user '{}' already exists", adminUsername);
            return;
        }

        if(StringUtils.isAllEmpty(adminPassword)){
            throw new IllegalStateException(
                    "app.security.admin.password or environment variable ADMIN_PASSWORD is not configured"
            );
        }

        User admin = User.builder()
                .username(adminUsername)
                .password(passwordEncoder.encode(adminPassword))
                .enabled(true)
                .accountNonExpired(true)
                .accountNonLocked(true)
                .credentialsNonExpired(true)
                .roles(Set.of(adminRole))
                .build();

        User savedAdmin = userRepository.save(admin);
        log.info("Default administrator '{}' created", savedAdmin.getUsername());

    }

    private Role ensureRole(String roleName){
        return roleRepository.findByName(roleName)
                .orElseGet(() -> {
                    Role role = Role.builder().name(roleName).build();
                    Role saved = roleRepository.save(role);
                    log.info("Role '{}' created", saved.getName());
                    return saved;
                });
    }


}
