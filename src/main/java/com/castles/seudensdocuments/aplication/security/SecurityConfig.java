package com.castles.seudensdocuments.aplication.security;

import com.castles.seudensdocuments.aplication.security.controller.LoginController;
import com.castles.seudensdocuments.aplication.security.dao.UserRepository;
import com.castles.seudensdocuments.aplication.security.filter.JwtAuthenticationFilter;
import com.castles.seudensdocuments.aplication.security.model.User;
import com.castles.seudensdocuments.aplication.security.service.JwtService;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.apache.hc.core5.http.HttpHeaders;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.servlet.util.matcher.MvcRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.servlet.handler.HandlerMappingIntrospector;

@Configuration
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final UserRepository userRepository;

    @Bean
    public UserDetailsService userDetailsService(){

        return username -> userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

    }

    @Bean
    public AuthenticationManager authenticationManager(UserDetailsService userDetailsService,
                                                       PasswordEncoder passwordEncoder){

        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(passwordEncoder);
        provider.setUserDetailsService(userDetailsService);

        return new ProviderManager(provider);
    }



    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    public SecurityFilterChain securityFilterChain(
            HttpSecurity httpSecurity,
            JwtService jwtService,
            HandlerMappingIntrospector introspector //Объект для проверки адресов
    ) throws Exception {

        // Конструктор проверок HTTP-запросов
        MvcRequestMatcher.Builder mvc = new MvcRequestMatcher.Builder(introspector);

        //Условие для проверки HTTP запроса
        RequestMatcher loginRequest = mvc.pattern(HttpMethod.POST, LoginController.API_LOGIN_PATH);

        //Обработчик ошибок аутентификации
        //Вызывается при недействительном JWT
        AuthenticationEntryPoint bearerEntryPoint = (request, response, exception) -> {

            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        };

        return httpSecurity
                //Отключаем защиту от CSRF - атак
                //В нашем API клиент самостоятельно передаёт JWT,
                //Мы не используем cookie для аутентификации,
                // которые браузер автоматически прикладывает к запросам.
                // Поэтому стандартная CSRF-защита для такой схемы аутентификации не требуется.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions ->
                        exceptions.authenticationEntryPoint(
                                bearerEntryPoint
                        ))
                .authorizeHttpRequests(auth -> auth

                        // Разрешаем внутреннюю обработку ошибок
                        // без дополнительной проверки прав доступа.
                        //
                        // Например, если при выполнении запроса
                        // произошла ошибка, Spring может выполнить
                        // внутреннюю переадресацию для её обработки.
                        //
                        // Без этого разрешения Spring Security
                        // может заблокировать саму обработку ошибки,
                        // и клиент вместо первоначальной ошибки
                        // получит ошибку аутентификации.
                        .dispatcherTypeMatchers(DispatcherType.ERROR)
                        .permitAll()

                        .requestMatchers(HttpMethod.POST, "api/login")
                        .permitAll()

                        .requestMatchers("/api/role", "/api/role/**")
                        .hasRole("ADMIN")

                        .requestMatchers("/api/user/check")
                        .authenticated()

                        .requestMatchers("/api/user")
                        .hasRole("ADMIN")

                        .anyRequest()
                        .authenticated()
                )
                        .addFilterBefore(
                                new JwtAuthenticationFilter(
                                        jwtService,
                                        loginRequest,
                                        bearerEntryPoint
                                ),
                                UsernamePasswordAuthenticationFilter.class
                        )

                .build();


    }

}
