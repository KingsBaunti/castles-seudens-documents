package com.castles.seudensdocuments.core.integration.controller;

import com.castles.seudensdocuments.aplication.StudentsDocumentsApplication;
import org.springframework.test.context.ContextConfiguration;

import com.castles.seudensdocuments.aplication.core.controller.StudentController;
import com.castles.seudensdocuments.aplication.core.service.StudentService;
import com.castles.seudensdocuments.aplication.security.SecurityConfig;
import com.castles.seudensdocuments.aplication.security.config.PasswordEncoderConfig;
import com.castles.seudensdocuments.aplication.security.controller.LoginController;
import com.castles.seudensdocuments.aplication.security.controller.RoleController;
import com.castles.seudensdocuments.aplication.security.dao.StoredTokenRepository;
import com.castles.seudensdocuments.aplication.security.dao.UserRepository;
import com.castles.seudensdocuments.aplication.security.dto.RoleRequestDto;
import com.castles.seudensdocuments.aplication.security.model.Role;
import com.castles.seudensdocuments.aplication.security.model.User;
import com.castles.seudensdocuments.aplication.security.service.JwtService;
import com.castles.seudensdocuments.aplication.security.service.LoginService;
import com.castles.seudensdocuments.aplication.security.service.RoleService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import com.fasterxml.jackson.databind.ObjectMapper;


import javax.crypto.SecretKey;
import org.springframework.security.access.AccessDeniedException;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(
        controllers = {LoginController.class, RoleController.class, StudentController.class},
        properties = {"spring.config.name=jwt-test", "app.jwt.ttl=2h"}
)
@Import({SecurityConfig.class, LoginService.class, JwtService.class, PasswordEncoderConfig.class})
@ContextConfiguration(classes = StudentsDocumentsApplication.class)
public class LoginControllerTest {

    private static final SecretKey SIGNING_KEY = Jwts.SIG.HS512.key().build();
    private static final long ADMIN_ID = 14L;
    private static final long STUDENT_ID = 88L;
    private static final String LOGIN_BODY = """
            {"username":"admin", "password":"test-password"}
            """;
    private static final String ROLE_BODY = """
            {"name": "ROLE_NEW"}
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private RoleController roleController;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private StoredTokenRepository storedTokenRepository;

    @MockitoBean
    private RoleService roleService;

    @MockitoBean
    private StudentService studentService;

    private User admin;

    //Создаём ключ чтобы не доставать его из Vault
    @DynamicPropertySource
    static void jwtKey(DynamicPropertyRegistry registry){
        registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(SIGNING_KEY.getEncoded()));
    }

    @BeforeEach
    void prepareAccount(){
        admin = User.builder()
                .id(ADMIN_ID)
                .username("admin")
                .password(passwordEncoder.encode("test-password"))
                .enabled(true)
                .roles(Set.of(Role.builder().name("ROLE_ADMIN").build()))
                .build();
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));

    }

    private ResultActions createRole(String token) throws Exception {
        return mvc.perform(post("/api/role")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(ROLE_BODY));
    }

    private String signedToken(UUID jti, SecretKey key, Instant expiry) {
        return Jwts.builder()
                .subject(Long.toString(ADMIN_ID))
                .id(jti.toString())
                .expiration(Date.from(expiry))
                .signWith(key, Jwts.SIG.HS512)
                .compact();
    }

    @Test
    void loginRecordsTokenAndBearerAuthenticatesUsingCurrentRoles() throws Exception{
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));

        String response = mvc.perform(post(LoginController.API_LOGIN_PATH)
                .contentType(MediaType.APPLICATION_JSON).content(LOGIN_BODY))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn().getResponse().getContentAsString();

        var body = objectMapper.readTree(response);
        String token = body.get("token").asText();
        Claims claims = Jwts.parser().verifyWith(SIGNING_KEY).build().parseSignedClaims(token).getPayload();
        UUID jti = UUID.fromString(claims.getId());
        Instant expiry = claims.getExpiration().toInstant();

        assertThat(claims.getSubject()).isEqualTo(Long.toString(ADMIN_ID));
        assertThat(expiry).isEqualTo(Instant.parse(body.get("expirationAt").asText()));
        assertThat(Duration.between(claims.getIssuedAt().toInstant(), expiry)).isEqualTo(Duration.ofHours(2));

        when(storedTokenRepository.findUserWithActiveToken(eq(jti), eq(ADMIN_ID), any(Instant.class)))
                .thenReturn(Optional.of(admin));
        when(roleService.createRole(any())).thenReturn(ResponseEntity.status(HttpStatus.CREATED).build());
        createRole(token).andExpect(status().isCreated());

        // Тот же JWT, но роль в БД изменилась. Доступ администратора должен пропасть сразу.
        admin.setRoles(Set.of(Role.builder().name("ROLE_USER").build()));
        createRole(token).andExpect(status().isForbidden());
        verify(roleService).createRole(any(RoleRequestDto.class));
    }

    @Test
    void requestWithoutTokenDoesNotReachStudentService() throws Exception {
        mvc.perform(get("/api/students/{id}", STUDENT_ID))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));

        verifyNoInteractions(storedTokenRepository, studentService);
    }

    @Test
    void requestWithValidTokenReachesStudentService() throws Exception {
        UUID jti = UUID.randomUUID();
        String token = signedToken(jti, SIGNING_KEY, Instant.now().plusSeconds(60));
        when(storedTokenRepository.findUserWithActiveToken(eq(jti), eq(ADMIN_ID), any(Instant.class)))
                .thenReturn(Optional.of(admin));
        when(studentService.getStudent(STUDENT_ID)).thenReturn(ResponseEntity.ok().build());

        mvc.perform(get("/api/students/{id}", STUDENT_ID)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        verify(studentService).getStudent(STUDENT_ID);
    }

    @Test
    void createRoleAnnotationRejectsNonAdmin() {
        // Вызываем бин контроллера напрямую, чтобы проверить @PreAuthorize отдельно от правил URL.
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "user", null, AuthorityUtils.createAuthorityList("ROLE_USER")
        ));
        SecurityContextHolder.setContext(context);

        try {
            RoleRequestDto request = new RoleRequestDto();
            request.setName("ROLE_NEW");

            assertThatThrownBy(() -> roleController.createRole(request))
                    .isInstanceOf(AccessDeniedException.class);
            verifyNoInteractions(roleService);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void wrongPasswordReturnsContractErrorWithoutStoringAToken() throws Exception {
        // Ошибка входа возвращает JSON и не создаёт запись токена.
        mvc.perform(post(LoginController.API_LOGIN_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_BODY.replace("test-password", "wrong-password")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Неверный логин или пароль"));
        verifyNoInteractions(storedTokenRepository, roleService);
    }

    @Test
    void expiredOrInvalidlySignedTokenIsRejectedBeforeDatabaseLookup() throws Exception {
        // Первому токену вышел срок, второй подписан другим ключом.
        UUID jti = UUID.randomUUID();
        createRole(signedToken(jti, SIGNING_KEY, Instant.now().minusSeconds(60)))
                .andExpect(status().isUnauthorized());
        createRole(signedToken(jti, Jwts.SIG.HS512.key().build(), Instant.now().plusSeconds(60)))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(storedTokenRepository, roleService);
    }

    @Test
    void validSignatureWithoutAnActiveStoredTokenIsRejected() throws Exception {
        // JWT ещё не истёк, но репозиторий не находит действующей записи.
        UUID jti = UUID.randomUUID();
        createRole(signedToken(jti, SIGNING_KEY, Instant.now().plusSeconds(60)))
                .andExpect(status().isUnauthorized());
        verify(storedTokenRepository).findUserWithActiveToken(eq(jti), eq(ADMIN_ID), any(Instant.class));
        verifyNoInteractions(roleService);
    }

}
