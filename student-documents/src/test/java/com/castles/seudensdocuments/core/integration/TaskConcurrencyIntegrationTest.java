package com.castles.seudensdocuments.core.integration;

import com.castles.seudensdocuments.aplication.core.config.AsyncConfig;
import com.castles.seudensdocuments.aplication.core.dao.TaskRepository;
import com.castles.seudensdocuments.aplication.core.model.Task;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskStatus;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskType;
import com.castles.seudensdocuments.aplication.core.service.ScheduledService;
import com.castles.seudensdocuments.aplication.core.service.task.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static com.castles.seudensdocuments.aplication.core.model.enums.TaskStatus.FAILED;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("taskAsync")
@SpringJUnitConfig({
        AsyncConfig.class,
        ScheduledService.class,
        AsyncTaskProcessor.class,
        TaskHandlerFactory.class,
        EmailTaskHandler.class
})
@TestPropertySource(properties = {
        "app.tasks.threads=10",
        "app.tasks.executor.queue-capacity=10",
        "app.tasks.executor.await-termination-session=30",
        "app.tasks.batch-size=10",
        "app.task.processing-timeout-minutes=1"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@Execution(ExecutionMode.SAME_THREAD)
@Timeout(5)
public class TaskConcurrencyIntegrationTest {

    @Autowired
    AsyncTaskProcessor processor;

    @Autowired
    ScheduledService scheduler;

    @Autowired
    ThreadPoolTaskExecutor pool;

    @MockitoBean
    TaskRepository repository;

    @MockitoBean
    TaskTransaction tx;

    @MockitoBean
    StubClient client;

    // Ожидаем запуска десяти рабочих потоков.
    private final CountDownLatch started = new CountDownLatch(10);

    // Управляем разрешением на завершение обработки.
    private final CountDownLatch release = new CountDownLatch(1);

    // Текущее количество выполняющихся задач.
    private final AtomicInteger active = new AtomicInteger();

    // Максимальное количество одновременно выполнявшихся задач.
    private final AtomicInteger peak = new AtomicInteger();

    // Сохраняем результаты асинхронных вызовов.
    private final List<CompletableFuture<Void>> jobs = new ArrayList<>();

    @BeforeEach
    void setUp() {

        // Каждый захват возвращает отдельную сущность.
        when(tx.claim(anyLong())).thenAnswer(call -> {

            Task task = new Task(TaskType.EMAIL, "{}");

            ReflectionTestUtils.setField( task, "id", call.getArgument(0, Long.class));

            ReflectionTestUtils.setField(task, "version", 7L);

            task.startProcessing();

            return Optional.of(task);
        });
    }

    @AfterEach
    void unblockThreads() {

        // Даже если проверка упала, потоки не должны зависнуть.
        release.countDown();
    }

    @Test
    @DisplayName("Spring запускает обработчик в отдельном потоке task-thread")
    void runsOnThread() throws Exception {

        // Проверяем наличие Spring-прокси.
        assertTrue(AopUtils.isAopProxy(processor));

        // Проверяем конфигурацию пула.
        assertEquals(10, pool.getCorePoolSize());
        assertEquals(10, pool.getMaxPoolSize());
        assertEquals(10, pool.getQueueCapacity());

        // Запоминаем поток, запустивший тест.
        Thread caller = Thread.currentThread();

        AtomicReference<Thread> thread = new AtomicReference<>();

        // Запоминаем поток, выполняющий обработку.
        doAnswer(call -> {

            thread.set(Thread.currentThread());

            return null;

        }).when(client).post( eq("/stub/email"), any(Task.class));

        processor.processTaskAsync(1L).get(5, SECONDS);

        assertNotNull(thread.get());

        // Потоки должны отличаться.
        assertNotSame(caller, thread.get());

        assertTrue(
                thread.get().getName().startsWith("task-thread-")
        );

        verify(tx).complete(1L, 7L);
    }

    @Test
    @DisplayName("Десять обработчиков одновременно находятся внутри HTTP-вызова")
    void runsTenAtOnce() throws Exception {

        occupyTenThreads();

        assertEquals(10, active.get());

        assertEquals(0, pool.getQueueSize());

        // Ни одна задача пока не должна завершиться.
        verify(tx, never()).complete( anyLong(), anyLong());

        releaseAndWait();

        assertEquals(0, active.get());

        // Проверяем завершение каждой задачи.
        for (long id = 1; id <= 10; id++) {

            verify(tx).complete(id, 7L);
        }
    }

    @Test
    @DisplayName("Одиннадцатая задача ждёт в очереди без дубля при повторной выборке")
    void queuesOnceAndRunsLater() throws Exception {

        occupyTenThreads();

        when(repository.findOldestIds(
                TaskStatus.NEW,
                PageRequest.of(0, 10)
        )).thenReturn(List.of(11L));

        // Дважды запускаем планировщик.
        scheduler.processTasks();

        scheduler.processTasks();

        verify(repository, times(2))
                .findOldestIds(
                        TaskStatus.NEW,
                        PageRequest.of(0, 10)
                );

        // В очереди должна находиться только одна задача.
        assertEquals(1, pool.getQueueSize());

        // Рабочий поток ещё не приступил к задаче 11.
        verify(tx, never()).claim(11L);

        // Освобождаем рабочие потоки.
        releaseAndWait();

        // Ожидаем завершения задачи из очереди.
        verify(tx, timeout(5000))
                .complete(11L, 7L);

        verify(tx).claim(11L);

        assertEquals(0, pool.getQueueSize());

        assertEquals(10, peak.get());
    }

    @Test
    @DisplayName("При полной очереди ID 21 отклоняется и принимается в следующем цикле")
    void retriesRejectedTask() throws Exception {

        // Занимаем все рабочие потоки.
        occupyTenThreads();

        // Заполняем очередь.
        for (long id = 11; id <= 20; id++) {

            jobs.add(processor.processTaskAsync(id));
        }

        assertEquals(10, pool.getQueueSize());

        ThreadPoolExecutor executor =
                pool.getThreadPoolExecutor();

        RejectedExecutionHandler policy =
                executor.getRejectedExecutionHandler();

        // Проверяем используемую политику отклонения.
        assertInstanceOf(
                ThreadPoolExecutor.AbortPolicy.class,
                policy
        );

        AtomicInteger rejected = new AtomicInteger();

        // Считаем реальные отказы, сохраняя исходную политику.
        executor.setRejectedExecutionHandler(
                (job, owner) -> {

                    rejected.incrementAndGet();

                    policy.rejectedExecution(job, owner);
                }
        );

        when(repository.findOldestIds(
                TaskStatus.NEW,
                PageRequest.of(0, 10)
        )).thenReturn(List.of(21L));

        // Пытаемся отправить задачу в переполненный пул.
        scheduler.processTasks();

        assertEquals(1, rejected.get());

        // Отклонённая задача не должна быть захвачена.
        verify(tx, never()).claim(21L);

        verify(tx, never()).fail(
                eq(21L),
                anyLong(),
                any()
        );

        // Освобождаем пул и ожидаем завершения принятых задач.
        releaseAndWait();

        for (long id = 1; id <= 20; id++) {

            verify(tx).complete(id, 7L);
        }

        // Повторно запускаем планировщик.
        scheduler.processTasks();

        verify(tx, timeout(5000))
                .complete(21L, 7L);

        verify(tx).claim(21L);

        // Повторного отказа быть не должно.
        assertEquals(1, rejected.get());

        // Лимит в десять одновременно выполняемых задач сохранён.
        assertEquals(10, peak.get());
    }

    @Test
    @DisplayName("Ошибка одной задачи не мешает остальным и последующим вызовам")
    void isolatesHandlerFailure() throws Exception {

        CountDownLatch secondStarted =
                new CountDownLatch(1);

        doAnswer(call -> {

            Task task = call.getArgument(1);

            if (task.getId() == 1L) {

                assertTrue(secondStarted.await(5, SECONDS));

                throw new IllegalStateException("Ошибка отправки");
            }

            if (task.getId() == 2L) {

                secondStarted.countDown();
            }

            return null;

        }).when(client).post(eq("/stub/email"), any(Task.class));

        when(tx.fail(
                1L,
                7L,
                "Ошибка отправки"
        )).thenReturn(FAILED);

        // Запускаем две задачи.
        var first = processor.processTaskAsync(1L);

        var second = processor.processTaskAsync(2L);

        CompletableFuture.allOf(first, second)
                .get(10, SECONDS);

        // Проверяем, что пул продолжает принимать задачи.
        processor.processTaskAsync(3L)
                .get(5, SECONDS);

        verify(tx).fail(
                1L,
                7L,
                "Ошибка отправки"
        );

        verify(tx, never()).complete(
                eq(1L),
                anyLong()
        );

        verify(tx).complete(2L, 7L);

        verify(tx).complete(3L, 7L);
    }

    // Вспомогательный метод для занятия всех десяти потоков.
    private void occupyTenThreads() throws Exception {

        doAnswer(call -> {

            int count = active.incrementAndGet();

            try {

                peak.accumulateAndGet(count, Math::max);

                // Сообщаем, что очередной поток приступил к работе.
                started.countDown();

                // Ожидаем разрешения на продолжение обработки.
                assertTrue(
                        release.await(15, SECONDS),
                        "Потоки не получили сигнал"
                );

                return null;

            } finally {

                active.decrementAndGet();
            }

        }).when(client).post(
                eq("/stub/email"),
                any(Task.class)
        );

        // Отправляем десять задач.
        for (long id = 1; id <= 10; id++) {

            jobs.add(processor.processTaskAsync(id));
        }

        // Ожидаем, пока все десять потоков начнут обработку.
        assertTrue(
                started.await(5, SECONDS),
                "Не стартовали все 10 обработчиков"
        );
    }

    // Разрешаем продолжить выполнение и ожидаем завершения.
    private void releaseAndWait() throws Exception {

        release.countDown();

        CompletableFuture.allOf(
                jobs.toArray(CompletableFuture<?>[]::new)
        ).get(5, SECONDS);
    }

}
