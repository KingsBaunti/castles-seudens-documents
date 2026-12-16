package com.castles.seudensdocuments.aplication.core.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

@Configuration
public class RestTemplateConfig {

    @Bean
    public RestTemplate restTemplate(RestTemplateBuilder builder,
                                     @Value("${app.tasks.stub-url}") String stubUrl,
                                     @Value("${app.tasks.connect_timeout_seconds}") long connectionTimeoutSeconds,
                                     @Value("${app.tasks.read_timeout_seconds}") long readTimeoutSeconds){
        return builder
                .rootUri(stubUrl)
                .connectTimeout(Duration.ofSeconds(connectionTimeoutSeconds))
                .readTimeout(Duration.ofSeconds(readTimeoutSeconds))
                .build();
    }

}
