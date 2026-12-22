package com.castles.seudensdocuments.core.integration.stub_service;


import com.castles.seudensdocuments.aplication.StudentsDocumentsApplication;
import com.castles.seudensdocuments.aplication.core.dao.TaskRepository;
import com.castles.seudensdocuments.aplication.core.model.Task;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskType;
import com.castles.seudensdocuments.aplication.core.service.ScheduledService;

import com.castles.seudensdocuments.aplication.core.service.task.TaskTransaction;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.support.NoOpTaskScheduler;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.castles.seudensdocuments.aplication.core.model.enums.TaskStatus.*;
import static com.castles.seudensdocuments.aplication.core.model.enums.TaskType.EMAIL;
import static com.castles.seudensdocuments.aplication.core.model.enums.TaskType.REPORT;
import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
@SpringBootTest(
        classes = {
                StudentsDocumentsApplication.class,
                TaskQueueIntegrationTest.ManualScheduling.class
        },
        properties = {
                "spring.config.location=classpath:/task-queue-it.properties",
                "spring.cloud.vault.enabled=false",
                "spring.docker.compose.enabled=false"
        }
)
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Execution(ExecutionMode.SAME_THREAD)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public class TaskQueueIntegrationTest {

        @TestConfiguration(proxyBeanMethods = false)
        static class ManualScheduling {

                @Bean
                TaskScheduler taskScheduler() {
                        return new NoOpTaskScheduler();
                }
        }

        @Container
        static final PostgreSQLContainer<?> POSTGRES =
                new PostgreSQLContainer<>("postgres:16")
                        .withDatabaseName("students_documents_bd")
                        .withUsername(
                                "queue_it_" +
                                        UUID.randomUUID().toString().substring(0, 8)
                        )
                        .withPassword(UUID.randomUUID().toString());


        @DynamicPropertySource
        static void properties(DynamicPropertyRegistry registry){
                registry.add(
                        "spring.datasource.url",
                        POSTGRES::getJdbcUrl
                );

                registry.add("spring.datasource.hikari.jdbc-url",
                        POSTGRES::getJdbcUrl
                );

                registry.add(
                        "spring.datasource.username",
                        POSTGRES::getUsername
                );

                registry.add(
                        "spring.datasource.password",
                        POSTGRES::getPassword
                );

                registry.add("spring.flyway.url",
                        POSTGRES::getJdbcUrl
                );

                registry.add("spring.flyway.user",
                        POSTGRES::getUsername
                );

                registry.add("spring.flyway.password",
                        POSTGRES::getPassword
                );

                registry.add("app.task.stub-url",
                        HTTP::url
                );

                registry.add(
                        "app.security.admin.username",
                        () -> USER
                );

                registry.add(
                        "app.security.admin.password",
                        () -> PASSWORD
                );

                byte[] key = new byte[64];

                new SecureRandom().nextBytes(key);

                String encoded = Base64.getEncoder()
                        .encodeToString(key);

                registry.add(
                        "JWT_SECRET_BASE64",
                        () -> encoded
                );

                registry.add(
                        "app.jwt.secret-base64",
                        () -> encoded
                );



        }

        @Autowired
        private ScheduledService scheduler;

        @Autowired
        private TaskTransaction transaction;

        @Autowired
        private PlatformTransactionManager transactionManager;

        private static final QueueHttpStub HTTP = new QueueHttpStub();

        private static final String USER = "queue-integration-admin";

        private static final String PASSWORD = UUID.randomUUID().toString();

        @Autowired
        private TaskRepository repository;

        @BeforeAll
        static void startHttpServer() {
                HTTP.start();
        }

        @AfterAll
        static void stopHttpServer() {
                HTTP.close();
        }

        @BeforeEach
        void prepare() {
                HTTP.reset();
        }

        @AfterEach
        void verifyHttp() {
                HTTP.verify();
        }


        @Test
        void successfulRetryKeepsFirstFailureCountAndClearsError() {

                // Создаём задачу
                Long id = create(REPORT);

                // Задаём последовательность ответов
                HTTP.reply(500);
                HTTP.reply(200);

                // Первый запуск шедулера
                scheduler.processTasks();

                Task failed = reload(id);

                assertEquals(FAILED, failed.getStatus());
                assertEquals(1, failed.getRetryAttempts());

                assertNotNull(failed.getErrorMessage());
                assertNotNull(failed.getProcessingStartedAt());

                // Второй запуск шедулера
                scheduler.processTasks();

                Task waiting = reload(id);

                assertEquals(IN_RETRY, waiting.getStatus());

                assertEquals(
                        failed.getProcessingStartedAt(),
                        waiting.getProcessingStartedAt()
                );

                assertEquals(
                        failed.getProcessedAt(),
                        waiting.getProcessedAt()
                );

                assertEquals(1, HTTP.calls().size());

                // Третий запуск шедулера
                scheduler.processTasks();

                Task done = reload(id);

                assertEquals(COMPLETED, done.getStatus());
                assertEquals(1, done.getRetryAttempts());

                assertNull(done.getErrorMessage());

                assertNotNull(done.getProcessingStartedAt());
                assertNotNull(done.getProcessedAt());

                assertEquals(2, HTTP.calls().size());
        }

        private Long create(TaskType type) {

                return repository.saveAndFlush(
                        new Task(type, "{\"value\":42}")
                ).getId();
        }

        private Task reload(Long id) {

                return repository.findById(id).orElseThrow();
        }

        @Test
        void onlyOneOfTwoWorkersCanClaimTheSameTask()
                throws Exception {

                Long id = create(EMAIL);

                CyclicBarrier start = new CyclicBarrier(2);

                Callable<Boolean> worker = () -> {

                        start.await(5, TimeUnit.SECONDS);

                        return transaction.claim(id).isPresent();
                };

                try (var pool = Executors.newFixedThreadPool(2)) {

                        var first = pool.submit(worker);

                        var second = pool.submit(worker);

                        boolean a = first.get(10, TimeUnit.SECONDS);

                        boolean b = second.get(10, TimeUnit.SECONDS);

                        assertNotEquals(
                                a,
                                b,
                                "Ровно один поток должен успешно захватить задачу"
                        );
                }

                assertEquals(
                        PROCESSING,
                        reload(id).getStatus()
                );

                assertTrue(transaction.claim(id).isEmpty());
        }

        @Test
        void claimAndBothResultsCommitDespiteAnOuterRollback() {

                Long success = create(EMAIL);
                Long failure = create(REPORT);

                new TransactionTemplate(transactionManager)
                        .executeWithoutResult(outer -> {

                                Task a = transaction.claim(success)
                                        .orElseThrow();

                                Task b = transaction.claim(failure)
                                        .orElseThrow();

                                transaction.complete(
                                        success,
                                        a.getVersion()
                                );

                                transaction.fail(
                                        failure,
                                        b.getVersion(),
                                        "Ошибка отчёта"
                                );

                                // Намеренно откатываем внешнюю транзакцию
                                outer.setRollbackOnly();
                        });

                assertEquals(
                        COMPLETED,
                        reload(success).getStatus()
                );

                assertEquals(
                        FAILED,
                        reload(failure).getStatus()
                );

                assertEquals(
                        1,
                        reload(failure).getRetryAttempts()
                );
        }


}
