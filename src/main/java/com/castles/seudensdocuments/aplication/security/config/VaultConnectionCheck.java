package com.castles.seudensdocuments.aplication.security.config;

import lombok.AllArgsConstructor;
import lombok.extern.java.Log;
import lombok.extern.log4j.Log4j;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Base64;

@Component
@AllArgsConstructor
@Slf4j
public class VaultConnectionCheck implements ApplicationRunner {

    private final Environment environment;

    public void run(ApplicationArguments args){
        String secret = environment.getProperty("JWT_SECRET_BASE64");
        if(secret == null){
            throw new IllegalStateException("JWT_SECRET_BASE64 не получен из Vault");
        }

        byte[] key = Base64.getDecoder().decode(secret);

        if(key.length != 64){
            throw new IllegalStateException("JWT-ключ должен содержать 64 байта");
        }

        log.info("JWT-ключ получен!");
    }

}
