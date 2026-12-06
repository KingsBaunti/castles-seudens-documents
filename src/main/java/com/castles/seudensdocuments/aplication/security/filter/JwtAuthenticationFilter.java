package com.castles.seudensdocuments.aplication.security.filter;

import com.castles.seudensdocuments.aplication.security.model.User;
import com.castles.seudensdocuments.aplication.security.service.JwtService;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;



@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter{

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final RequestMatcher loginRequests;
    private final AuthenticationEntryPoint authenticationEntryPoint;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // На /api/login клиент приходит за токеном
        return loginRequests.matches(request);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException{

        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);

        // Без Bearer передаём запрос дальше. Правила доступа решат,
        // может ли этот маршрут работать без аутентификации.
        if (authorization == null
                || !authorization.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            filterChain.doFilter(request, response);
            return;
        }

        User user;

        try {
            // Убираем "Bearer " и передаём в сервис сам JWT.
            String token = authorization.substring(BEARER_PREFIX.length());
            user = jwtService.authenticate(token);
        } catch (JwtException | AuthenticationException | IllegalArgumentException ex) {
            // Токен или аккаунт не прошёл проверку. До контроллера запрос не дойдёт.
            SecurityContextHolder.clearContext();
            authenticationEntryPoint.commence(
                    request,
                    response,
                    new BadCredentialsException("Invalid bearer token", ex)
            );
            return;
        }

        // Пользователь уже проверен сервисом. Создаём объект, по которому
        // Spring узнает, кто сделал запрос и какие у него роли.
        // Второй аргумент — credentials. На этом шаге пароль не нужен.
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                user,
                null,
                user.getAuthorities()
        );

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);

        // Теперь Spring сможет применить правила доступа.
        filterChain.doFilter(request, response);
    }



}
