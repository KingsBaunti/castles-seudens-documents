package com.castles.seudensdocuments.core.integration.stub_service;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

final class QueueHttpStub implements AutoCloseable {

    // Информация о полученном HTTP-запросе
    record Call(
            String method,
            String path,
            String contentType,
            String body
    ) {}

    // Запланированный ответ сервера
    private record Reply(
            int status,
            Runnable check
    ) {}

    // Очередь запланированных ответов
    private final Queue<Reply> replies =
            new ConcurrentLinkedQueue<>();

    // История полученных HTTP-запросов
    private final List<Call> calls =
            new CopyOnWriteArrayList<>();

    // Ошибка, возникшая в потоке HTTP-сервера
    private final AtomicReference<Throwable> failure =
            new AtomicReference<>();

    // Имитация обрыва соединения
    private volatile boolean disconnect;

    // Встроенный HTTP-сервер Java
    private HttpServer server;

    // Запуск HTTP-сервера
    synchronized void start() {

        if (server != null) {
            return;
        }

        try {

            var address = new InetSocketAddress(
                    "127.0.0.1",
                    0
            );

            server = HttpServer.create(address, 0);

            server.createContext("/", this::handle);

            server.start();

        } catch (IOException e) {

            throw new UncheckedIOException(e);
        }
    }

    // Получение адреса HTTP-сервера
    synchronized String url() {

        start();

        return "http://127.0.0.1:"
                + server.getAddress().getPort();
    }

    // Добавление запланированного ответа
    void reply(int status) {

        reply(status, () -> {});
    }

    // Добавление ответа с дополнительной проверкой
    void reply(int status, Runnable check) {

        replies.add(new Reply(status, check));
    }

    // Имитация обрыва соединения без ответа
    void disconnectWithoutResponse() {

        disconnect = true;
    }

    // Получение истории запросов
    List<Call> calls() {

        return List.copyOf(calls);
    }

    // Очистка состояния перед каждым тестом
    void reset() {

        replies.clear();
        calls.clear();
        failure.set(null);
        disconnect = false;
    }

    // Проверка результатов после каждого теста
    void verify() {

        Throwable error = failure.get();

        if (error != null) {

            throw new AssertionError(
                    "Ошибка в HTTP-заглушке",
                    error
            );
        }

        if (!replies.isEmpty()) {

            throw new AssertionError(
                    "Не использовано ответов: " + replies.size()
            );
        }
    }

    // Обработка входящего HTTP-запроса
    private void handle(HttpExchange exchange) {

        try (exchange) {

            // Читаем тело запроса
            String body = new String(
                    exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8
            );

            // Сохраняем информацию о запросе
            calls.add(new Call(
                    exchange.getRequestMethod(),
                    exchange.getRequestURI().getPath(),
                    exchange.getRequestHeaders()
                            .getFirst("Content-Type"),
                    body
            ));

            // Закрываем соединение без отправки ответа
            if (disconnect) {
                return;
            }

            // Получаем следующий запланированный ответ
            Reply reply = replies.poll();

            if (reply == null) {

                throw new AssertionError(
                        "Лишний запрос " + exchange.getRequestURI()
                );
            }

            // Выполняем дополнительную проверку
            reply.check().run();

            // Формируем JSON ответа
            String json = reply.status() < 400
                    ? "{\"success\":true}"
                    : "{\"success\":false,\"error\":\"Stub error\"}";

            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);

            // Устанавливаем Content-Type
            exchange.getResponseHeaders().set(
                    "Content-Type",
                    "application/json"
            );

            // Отправляем HTTP-статус и длину ответа
            exchange.sendResponseHeaders(
                    reply.status(),
                    bytes.length
            );

            // Отправляем тело ответа
            exchange.getResponseBody().write(bytes);

        } catch (IOException | RuntimeException | AssertionError e) {

            failure.compareAndSet(null, e);
        }
    }

    // Остановка HTTP-сервера
    @Override
    public synchronized void close() {

        if (server != null) {

            server.stop(0);
            server = null;
        }
    }
}