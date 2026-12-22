package com.castles.stub;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

@SpringBootApplication

public class StubApplication {

    public static void main(String[] args){
        SpringApplication.run(StubApplication.class, args);
    }

    @Bean
    BooleanSupplier shouldFail(){
        return () -> ThreadLocalRandom.current().nextBoolean();
    }
}
