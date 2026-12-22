package com.castles.stub;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Map;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "server.address=127.0.0.1"
)
@Execution(ExecutionMode.SAME_THREAD)
class StubHttpIntegrationTest {

    // HTTP-клиент для отправки запросов к настоящему серверу
    @Autowired
    private TestRestTemplate client;

    // Подменяем генератор случайного результата
    @MockitoBean(enforceOverride = true)
    private BooleanSupplier shouldFail;

    // Проверяем успешное выполнение обоих типов задач
    @ParameterizedTest(name = "{0} возвращает 200")
    @ValueSource(strings = {
            "/stub/email",
            "/stub/report"
    })
    void successfulResponseOverHttp(String path) {

        // Указываем, что ошибка возникнуть не должна
        when(shouldFail.getAsBoolean()).thenReturn(false);

        // Отправляем POST-запрос
        var response = client.postForEntity(
                path,
                payload(path),
                JsonNode.class
        );

        // Проверяем HTTP-статус
        assertEquals(
                HttpStatus.OK,
                response.getStatusCode()
        );

        // Получаем тело ответа
        JsonNode body = response.getBody();

        // Проверяем наличие тела ответа
        assertNotNull(body);

        // Проверяем наличие результата
        assertFalse(body.path("result").asText().isBlank());

        // Проверяем наличие идентификатора
        assertFalse(body.path("id").asText().isBlank());

        // Проверяем отсутствие ошибки
        assertFalse(body.has("error"));

        // Проверяем, что генератор результата был вызван один раз
        verify(shouldFail).getAsBoolean();
    }

    // Проверяем ошибку выполнения обоих типов задач
    @ParameterizedTest(name = "{0} возвращает 500")
    @ValueSource(strings = {
            "/stub/email",
            "/stub/report"
    })
    void failedResponseOverHttp(String path) {

        // Принудительно вызываем ошибку
        when(shouldFail.getAsBoolean()).thenReturn(true);

        // Отправляем POST-запрос
        var response = client.postForEntity(
                path,
                payload(path),
                JsonNode.class
        );

        // Проверяем HTTP-статус
        assertEquals(
                HttpStatus.INTERNAL_SERVER_ERROR,
                response.getStatusCode()
        );

        // Получаем тело ответа
        JsonNode body = response.getBody();

        // Проверяем наличие тела ответа
        assertNotNull(body);

        // Проверяем наличие сообщения об ошибке
        assertFalse(body.path("error").asText().isBlank());

        // Проверяем отсутствие успешного результата
        assertFalse(body.has("result"));

        // Проверяем, что генератор результата был вызван один раз
        verify(shouldFail).getAsBoolean();
    }

    // Формируем тело запроса в зависимости от конечной точки
    private Map<String, Object> payload(String path) {

        if (path.equals("/stub/email")) {
            return Map.of(
                    "to", "student@example.com",
                    "subject", "Справка готова"
            );
        }

        return Map.of(
                "report", "students",
                "year", 2026
        );
    }
}